package com.mathprobe.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mathprobe.common.BizException;
import com.mathprobe.common.ErrorCode;
import com.mathprobe.config.DataProperties;
import com.mathprobe.domain.enums.DifficultyLevel;
import com.mathprobe.domain.enums.ItemType;
import com.mathprobe.domain.model.Item;
import com.mathprobe.domain.model.ItemOption;
import com.mathprobe.domain.model.KnowledgePoint;
import com.mathprobe.domain.model.Misconception;
import com.mathprobe.engine.ItemGenerator;
import com.mathprobe.mapper.ItemMapper;
import com.mathprobe.psychometric.AbilityScale;
import com.mathprobe.view.Views.DomainView;
import com.mathprobe.view.Views.KpView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * 题库目录：启动时把知识图谱、错因字典、精编题库与程序化题目装配成内存索引。
 *
 * <p>为什么放内存：题量在千级、只读、按 θ 检索要毫秒级；数据库只作为"统计仓库"（item / item_stat 表），
 * 不参与每次选题的查询。装配完成后写入 item 表，便于运营侧用 SQL 核对题量与参数。</p>
 *
 * <p>装配失败（JSON 结构错误、知识点对不上）时逐题跳过并记录 WARN，而不是整站起不来；只有目录文件本身
 * 不可读时才抛错。</p>
 *
 * @author mathprobe
 */
@Service
public class CatalogService implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(CatalogService.class);

    private static final String DEFAULT_VERSION = "1.0";

    private static final String KNOWLEDGE_POINTS_LOCATION = "classpath:data/knowledge-points.json";

    private static final String MISCONCEPTIONS_LOCATION = "classpath:data/misconceptions.json";

    private static final int MIN_OPTION_COUNT = 2;

    private final ObjectMapper json;

    private final DataProperties dataProperties;

    private final ItemGenerator itemGenerator;

    private final ItemMapper itemMapper;

    private final List<Item> items = new ArrayList<>();

    private final Map<String, Item> itemByKey = new HashMap<>();

    private final Map<String, KnowledgePoint> knowledgePoints = new LinkedHashMap<>();

    private final Map<String, Misconception> misconceptions = new LinkedHashMap<>();

    private final Map<String, String> domainNames = new LinkedHashMap<>();

    private final Map<Integer, Integer> itemCountByGrade = new TreeMap<>();

    private final Map<String, Integer> itemCountByKp = new HashMap<>();

    private String version = DEFAULT_VERSION;

    private volatile boolean ready;

    public CatalogService(ObjectMapper json, DataProperties dataProperties, ItemGenerator itemGenerator,
                          ItemMapper itemMapper) {
        this.json = json;
        this.dataProperties = dataProperties;
        this.itemGenerator = itemGenerator;
        this.itemMapper = itemMapper;
    }

    /**
     * 应用就绪后装配一次（此时 SQL 初始化脚本已执行完毕，写库不会踩空表）。
     *
     * @param args 启动参数
     */
    @Override
    public void run(ApplicationArguments args) {
        ensureReady();
    }

    /**
     * 幂等装配。所有对外方法都会先调用它，因此即使请求先于 runner 到达也不会读到空目录。
     */
    public synchronized void ensureReady() {
        if (ready) {
            return;
        }
        Instant began = Instant.now();
        try {
            readKnowledgePoints();
            readMisconceptions();
            readCuratedItems();
            readGeneratedItems();
            items.sort(Comparator.comparingInt(Item::getGrade).thenComparing(Item::getItemKey));
            rebuildIndexes();
            persistWarehouse();
            ready = true;
            LOGGER.info("catalog ready: version={}, items={}, kp={}, domains={}, cost={}ms", version,
                    items.size(), knowledgePoints.size(), domainNames.size(),
                    Duration.between(began, Instant.now()).toMillis());
        } catch (IOException ex) {
            throw new IllegalStateException("题库装配失败，请检查 data 目录：" + ex.getMessage(), ex);
        }
    }

    /**
     * 全部题目（只读视图）。
     *
     * @return 题目
     */
    public List<Item> getItems() {
        ensureReady();
        return List.copyOf(items);
    }

    /**
     * 按编码取题。
     *
     * @param itemKey 题目编码
     * @return 题目
     */
    public Optional<Item> findItem(String itemKey) {
        ensureReady();
        return Optional.ofNullable(itemByKey.get(itemKey));
    }

    /**
     * 按编码取题，不存在抛业务异常。
     *
     * @param itemKey 题目编码
     * @return 题目
     */
    public Item requireItem(String itemKey) {
        return findItem(itemKey).orElseThrow(() -> new BizException(ErrorCode.PARAM_INVALID,
                "unknown item: " + itemKey));
    }

    /**
     * 知识点。
     *
     * @param code 编码
     * @return 知识点，不存在返回 null
     */
    public KnowledgePoint findKnowledgePoint(String code) {
        ensureReady();
        return knowledgePoints.get(code);
    }

    /**
     * 知识点名称，未知编码回退为编码本身。
     *
     * @param code 编码
     * @return 名称
     */
    public String knowledgePointName(String code) {
        KnowledgePoint kp = findKnowledgePoint(code);
        return kp == null ? code : kp.getName();
    }

    /**
     * 领域名称。
     *
     * @param code 领域编码
     * @return 名称
     */
    public String domainName(String code) {
        ensureReady();
        return domainNames.getOrDefault(code, code);
    }

    /**
     * 错因。
     *
     * @param code 编码
     * @return 错因，不存在返回 null
     */
    public Misconception findMisconception(String code) {
        ensureReady();
        return code == null ? null : misconceptions.get(code);
    }

    /**
     * 错因字典（按文件顺序）。
     *
     * @return 错因
     */
    public List<Misconception> getMisconceptions() {
        ensureReady();
        return List.copyOf(misconceptions.values());
    }

    /**
     * 领域列表（按文件顺序）。
     *
     * @return 领域
     */
    public List<DomainView> getDomains() {
        ensureReady();
        return domainNames.entrySet().stream()
                .map(entry -> new DomainView(entry.getKey(), entry.getValue()))
                .toList();
    }

    /**
     * 各年级题量。
     *
     * @return 年级 → 题量
     */
    public Map<Integer, Integer> getItemCountByGrade() {
        ensureReady();
        return new TreeMap<>(itemCountByGrade);
    }

    /**
     * 各知识点题量。
     *
     * @return 知识点 → 题量
     */
    public Map<String, Integer> getItemCountByKp() {
        ensureReady();
        return new HashMap<>(itemCountByKp);
    }

    /**
     * 题库版本。
     *
     * @return 版本号
     */
    public String getVersion() {
        ensureReady();
        return version;
    }

    /**
     * 题量。
     *
     * @return 题量
     */
    public int getItemCount() {
        ensureReady();
        return items.size();
    }

    /**
     * 知识点列表（带题量统计，按年级、编码排序）。
     *
     * @return 知识点
     */
    public List<KpView> getKnowledgePoints() {
        ensureReady();
        return knowledgePoints.values().stream()
                .map(kp -> new KpView(kp.getCode(), kp.getName(), kp.getGrade(), kp.getDomain(),
                        domainName(kp.getDomain()), itemCountByKp.getOrDefault(kp.getCode(), 0)))
                .sorted(Comparator.comparingInt(KpView::grade).thenComparing(KpView::code))
                .toList();
    }

    private void rebuildIndexes() {
        for (Item item : items) {
            itemByKey.put(item.getItemKey(), item);
            itemCountByGrade.merge(item.getGrade(), 1, Integer::sum);
            itemCountByKp.merge(item.getKpCode(), 1, Integer::sum);
        }
    }

    private void readKnowledgePoints() throws IOException {
        JsonNode root = readTree(KNOWLEDGE_POINTS_LOCATION);
        version = textOrDefault(root, DEFAULT_VERSION, "version");
        JsonNode domains = root.get("domains");
        if (domains != null && domains.isArray()) {
            for (JsonNode node : domains) {
                String code = text(node, "code");
                String name = text(node, "name");
                if (code != null && name != null) {
                    domainNames.put(code, name);
                }
            }
        }
        JsonNode points = root.get("knowledgePoints");
        if (points == null || !points.isArray() || points.isEmpty()) {
            throw new IOException("knowledge-points.json 缺少 knowledgePoints");
        }
        for (JsonNode node : points) {
            KnowledgePoint kp = new KnowledgePoint();
            kp.setCode(text(node, "code"));
            kp.setName(text(node, "name"));
            kp.setGrade(intOf(node, 1, "grade"));
            kp.setDomain(text(node, "domain"));
            if (kp.getCode() == null || kp.getName() == null) {
                LOGGER.warn("skip malformed knowledge point: {}", node);
                continue;
            }
            knowledgePoints.put(kp.getCode(), kp);
        }
    }

    private void readMisconceptions() throws IOException {
        JsonNode root = readTree(MISCONCEPTIONS_LOCATION);
        JsonNode array = root.isArray() ? root : firstArray(root, "items", "misconceptions");
        if (array == null) {
            LOGGER.warn("misconceptions.json 没有数组，错因字典为空");
            return;
        }
        for (JsonNode node : array) {
            Misconception item = new Misconception();
            item.setCode(text(node, "code"));
            item.setLabel(textOrDefault(node, "", "label", "name"));
            item.setDescription(textOrDefault(node, "", "description", "desc"));
            if (item.getCode() == null) {
                continue;
            }
            misconceptions.put(item.getCode(), item);
        }
    }

    private void readCuratedItems() throws IOException {
        ResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources(dataProperties.getCuratedLocations());
        int loaded = 0;
        for (Resource resource : resources) {
            try (InputStream in = resource.getInputStream()) {
                JsonNode root = json.readTree(in);
                int fileGrade = intOf(root, 0, "grade");
                JsonNode array = firstArray(root, "items");
                if (array == null) {
                    LOGGER.warn("skip bank without items array: {}", resource.getFilename());
                    continue;
                }
                for (JsonNode node : array) {
                    Item item = toCuratedItem(node, fileGrade);
                    if (item != null && addItem(item)) {
                        loaded++;
                    }
                }
            } catch (IOException ex) {
                LOGGER.error("bank read failed: {}", resource.getFilename(), ex);
            }
        }
        LOGGER.info("curated items loaded: {}", loaded);
    }

    private Item toCuratedItem(JsonNode node, int fileGrade) {
        String id = text(node, "id", "itemKey");
        if (id == null || id.isBlank()) {
            LOGGER.warn("skip curated item without id");
            return null;
        }
        Item item = new Item();
        item.setItemKey(id.trim());
        item.setGrade(intOf(node, fileGrade, "grade"));
        item.setSemester(intOf(node, 1, "semester"));
        item.setKpCode(text(node, "kp", "kpCode", "knowledgePoint"));
        item.setType(textOrDefault(node, "fill", "type"));
        item.setLevel(textOrDefault(node, "medium", "level"));
        item.setStem(text(node, "stem", "question"));
        item.setAnswer(text(node, "answer", "correctAnswer"));
        item.setExplain(textOrDefault(node, "", "explain", "explanation", "analysis"));
        item.setSource("CURATED");

        List<ItemOption> options = parseOptions(node.get("options"));
        item.setOptions(options);
        item.setOptionsJson(writeJson(options));

        JsonNode aliases = node.get("aliases");
        if (aliases == null) {
            aliases = node.get("answerAliases");
        }
        List<String> aliasList = toStringList(aliases);
        item.setAnswerAliases(aliasList);
        item.setAnswerAliasesJson(writeJson(aliasList));

        if (!applyIrt(item)) {
            return null;
        }
        return item;
    }

    private List<ItemOption> parseOptions(JsonNode array) {
        List<ItemOption> options = new ArrayList<>();
        if (array == null || !array.isArray()) {
            return options;
        }
        for (JsonNode node : array) {
            String key = text(node, "key", "label");
            String text = text(node, "text", "content", "value");
            if (key == null || text == null) {
                LOGGER.warn("skip malformed option: {}", node);
                continue;
            }
            options.add(new ItemOption(key.trim(), text.trim(), text(node, "misconception")));
        }
        return options;
    }

    private void readGeneratedItems() {
        List<Item> generated = itemGenerator.generate(knowledgePoints.keySet());
        int loaded = 0;
        for (Item item : generated) {
            if (applyIrt(item) && addItem(item)) {
                loaded++;
            }
        }
        LOGGER.info("generated items loaded: {}", loaded);
    }

    /**
     * 给题目补齐 IRT 参数并做合法性校验。
     *
     * @param item 题目
     * @return 是否通过校验
     */
    private boolean applyIrt(Item item) {
        if (item.getStem() == null || item.getStem().isBlank()) {
            LOGGER.warn("skip item without stem: {}", item.getItemKey());
            return false;
        }
        if (item.getAnswer() == null || item.getAnswer().isBlank()) {
            LOGGER.warn("skip item without answer: {}", item.getItemKey());
            return false;
        }
        if (knowledgePoints.get(item.getKpCode()) == null) {
            LOGGER.warn("skip item with unknown kp: {}, kp={}", item.getItemKey(), item.getKpCode());
            return false;
        }
        ItemType type;
        DifficultyLevel level;
        try {
            type = ItemType.fromCode(item.getType());
            level = DifficultyLevel.fromCode(item.getLevel());
        } catch (IllegalArgumentException ex) {
            LOGGER.warn("skip item with unknown type/level: {}, type={}, level={}", item.getItemKey(),
                    item.getType(), item.getLevel());
            return false;
        }
        if (item.getGrade() < AbilityScale.MIN_GRADE || item.getGrade() > AbilityScale.MAX_GRADE) {
            LOGGER.warn("skip item with grade out of range: {}, grade={}", item.getItemKey(), item.getGrade());
            return false;
        }
        if (type == ItemType.SINGLE) {
            if (item.getOptions() == null || item.getOptions().size() < MIN_OPTION_COUNT) {
                LOGGER.warn("skip single-choice item without options: {}", item.getItemKey());
                return false;
            }
            boolean answerFound = false;
            for (ItemOption option : item.getOptions()) {
                if (option.getKey().equalsIgnoreCase(item.getAnswer())) {
                    answerFound = true;
                }
            }
            if (!answerFound) {
                LOGGER.warn("skip single-choice item whose answer is not an option key: {}", item.getItemKey());
                return false;
            }
        }
        item.setDiscrimination(level.getDiscrimination());
        item.setDifficulty(AbilityScale.meanOfGrade(item.getGrade()) + level.getDifficultyOffset());
        item.setGuessing(type.getDefaultGuess());
        return true;
    }

    private boolean addItem(Item item) {
        if (itemByKey.containsKey(item.getItemKey())) {
            LOGGER.debug("duplicate item skipped: {}", item.getItemKey());
            return false;
        }
        itemByKey.put(item.getItemKey(), item);
        items.add(item);
        return true;
    }

    private void persistWarehouse() {
        try {
            int rows = 0;
            for (Item item : items) {
                rows += itemMapper.upsert(item);
            }
            LOGGER.info("item warehouse synced, rows={}", rows);
        } catch (RuntimeException ex) {
            LOGGER.warn("item warehouse sync skipped: {}", ex.getMessage());
        }
    }

    private JsonNode readTree(String location) throws IOException {
        ResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource resource = resolver.getResource(location);
        if (!resource.exists()) {
            throw new IOException("resource not found: " + location);
        }
        try (InputStream in = resource.getInputStream()) {
            return json.readTree(in);
        }
    }

    private static JsonNode firstArray(JsonNode root, String... names) {
        for (String name : names) {
            JsonNode node = root.get(name);
            if (node != null && node.isArray()) {
                return node;
            }
        }
        return null;
    }

    private static String text(JsonNode node, String... names) {
        for (String name : names) {
            JsonNode value = node.get(name);
            if (value != null && !value.isNull()) {
                return value.asText();
            }
        }
        return null;
    }

    private static String textOrDefault(JsonNode node, String fallback, String... names) {
        String value = text(node, names);
        return value == null ? fallback : value;
    }

    private static int intOf(JsonNode node, int fallback, String... names) {
        for (String name : names) {
            JsonNode value = node.get(name);
            if (value != null && value.isNumber()) {
                return value.asInt();
            }
        }
        return fallback;
    }

    private static List<String> toStringList(JsonNode array) {
        List<String> values = new ArrayList<>();
        if (array != null && array.isArray()) {
            for (JsonNode node : array) {
                if (node != null && !node.isNull()) {
                    values.add(node.asText());
                }
            }
        }
        return values;
    }

    private String writeJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (IOException ex) {
            LOGGER.warn("json serialize failed: {}", ex.getMessage());
            return null;
        }
    }
}

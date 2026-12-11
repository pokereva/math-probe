package com.mathprobe.engine;

import com.mathprobe.config.DataProperties;
import com.mathprobe.domain.enums.DifficultyLevel;
import com.mathprobe.domain.enums.ItemType;
import com.mathprobe.domain.model.Item;
import com.mathprobe.psychometric.AbilityScale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 程序化题目生成器。
 *
 * <p>为什么要有它：精编题库再大也有上限，而自适应测评需要"难度连续可调"的题源。生成器按参数随机化
 * 数值，同一模板可产出无限多道同构题，答案由程序算出、永远不会错，且天然抵抗"背题"。</p>
 *
 * <p>种子固定（家族编码 + 实例序号），因此每次启动生成的题目完全一致，便于复现与回归测试。</p>
 *
 * @author mathprobe
 */
@Component
public class ItemGenerator {

    private static final Logger log = LoggerFactory.getLogger(ItemGenerator.class);

    private static final DifficultyLevel[] LEVELS = DifficultyLevel.values();

    private static final int DECIMAL_SCALE = 2;

    private final DataProperties dataProperties;

    private final List<Family> families = new ArrayList<>();

    public ItemGenerator(DataProperties dataProperties) {
        this.dataProperties = dataProperties;
        registerFamilies();
    }

    /**
     * 生成全部题目。
     *
     * @param knownKpCodes 目录中存在的知识点编码，用于过滤，避免生成器与目录脱节
     * @return 生成的题目
     */
    public List<Item> generate(Set<String> knownKpCodes) {
        int instances = Math.max(1, dataProperties.getGeneratorInstances());
        List<Item> items = new ArrayList<>(families.size() * instances);
        for (Family family : families) {
            if (knownKpCodes != null && !knownKpCodes.contains(family.kpCode())) {
                log.warn("生成器家族 {} 的知识点 {} 不在目录中，已跳过", family.code(), family.kpCode());
                continue;
            }
            for (int i = 0; i < instances; i++) {
                DifficultyLevel level = LEVELS[i % LEVELS.length];
                Random random = new Random(1_000_003L * family.code().hashCode() + 7919L * (i + 1));
                Draft draft = family.producer().make(random, level);
                if (draft == null) {
                    continue;
                }
                items.add(toItem(family, i, level, draft));
            }
        }
        return items;
    }

    private Item toItem(Family family, int index, DifficultyLevel level, Draft draft) {
        Item item = new Item();
        item.setItemKey("gen-" + family.code() + "-" + (index + 1));
        item.setGrade(family.grade());
        item.setSemester(level == DifficultyLevel.HARD ? 2 : 1);
        item.setKpCode(family.kpCode());
        item.setType(ItemType.FILL.getCode());
        item.setLevel(level.getCode());
        item.setStem(draft.stem());
        item.setOptions(new ArrayList<>());
        item.setOptionsJson("[]");
        item.setAnswer(draft.answer());
        item.setAnswerAliases(new ArrayList<>(draft.aliases()));
        item.setAnswerAliasesJson(toJsonArray(draft.aliases()));
        item.setDiscrimination(level.getDiscrimination());
        item.setDifficulty(AbilityScale.meanOfGrade(family.grade()) + level.getDifficultyOffset());
        item.setGuessing(ItemType.FILL.getDefaultGuess());
        item.setExplain(draft.explain());
        item.setSource("GENERATED");
        item.setFamily(family.code());
        return item;
    }

    private void registerFamilies() {
        families.add(new Family("add-carry", 1, "add-sub-20", this::addCarry));
        families.add(new Family("mul-table", 2, "mul-div-basic", this::mulTable));
        families.add(new Family("mul-multi", 3, "multi-digit-mul", this::mulMulti));
        families.add(new Family("mixed-op", 4, "mixed-operation", this::mixedOp));
        families.add(new Family("decimal-op", 5, "decimal-operation", this::decimalOp));
        families.add(new Family("factor", 5, "factor-multiple", this::factor));
        families.add(new Family("area", 5, "area-perimeter", this::area));
        families.add(new Family("fraction-add", 6, "fraction-operation", this::fractionAdd));
        families.add(new Family("percent", 6, "ratio-percent", this::percent));
        families.add(new Family("circle", 6, "circle-area", this::circle));
        families.add(new Family("neg-add", 7, "rational-number", this::negAdd));
        families.add(new Family("linear-eq", 7, "linear-equation", this::linearEquation));
        families.add(new Family("system", 8, "linear-system", this::linearSystem));
        families.add(new Family("quadratic", 9, "quadratic-equation", this::quadratic));
        families.add(new Family("probability", 9, "probability-basic", this::probability));
        families.add(new Family("trig", 10, "trig-basic", this::trig));
        families.add(new Family("vector", 10, "vector-plane", this::vector));
        families.add(new Family("sequence", 11, "sequence", this::sequence));
        families.add(new Family("derivative", 12, "derivative", this::derivative));
        families.add(new Family("complex", 12, "complex-number", this::complex));
    }

    // ------------------------------------------------------------------ 小学

    private Draft addCarry(Random random, DifficultyLevel level) {
        int a;
        int b;
        int answer;
        String stem;
        String explain;
        if (level == DifficultyLevel.EASY) {
            a = in(random, 1, 8);
            b = in(random, 1, 10 - a);
            answer = a + b;
            stem = a + " + " + b + " = ？";
            explain = "把 " + a + " 和 " + b + " 合起来数，一共是 " + answer + "。";
        } else if (level == DifficultyLevel.MEDIUM) {
            a = in(random, 6, 9);
            b = in(random, 10 - a, 9);
            answer = a + b;
            stem = a + " + " + b + " = ？";
            explain = "个位相加满十要进一：" + a + " + " + b + " 个位是 " + ((a + b) % 10)
                    + "，向十位进 1，结果是 " + answer + "。";
        } else {
            a = in(random, 11, 18);
            b = in(random, a - 10, 9);
            answer = a - b;
            stem = a + " − " + b + " = ？";
            explain = "个位不够减，从十位退 1 当 10 再减：" + a + " − " + b + " = " + answer + "。";
        }
        return new Draft(stem, String.valueOf(answer), List.of(), explain);
    }

    private Draft mulTable(Random random, DifficultyLevel level) {
        int a = in(random, 2, 9);
        int b = in(random, 2, 9);
        if (level == DifficultyLevel.EASY) {
            return new Draft(a + " × " + b + " = ？", String.valueOf(a * b), List.of(),
                    "乘法口诀：" + a + " × " + b + " = " + a * b + "。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            int product = a * b;
            return new Draft("一个数乘 " + b + " 得 " + product + "，这个数是多少？", String.valueOf(a), List.of(),
                    "用除法求因数：" + product + " ÷ " + b + " = " + a + "。");
        }
        int c = in(random, 2, 20);
        return new Draft(a + " × " + b + " + " + c + " = ？", String.valueOf(a * b + c), List.of(),
                "先算乘法 " + a + " × " + b + " = " + a * b + "，再加 " + c + "，得 " + (a * b + c) + "。");
    }

    private Draft mulMulti(Random random, DifficultyLevel level) {
        int a;
        int b;
        if (level == DifficultyLevel.EASY) {
            a = in(random, 12, 49);
            b = in(random, 3, 9);
        } else if (level == DifficultyLevel.MEDIUM) {
            a = in(random, 101, 499);
            b = in(random, 3, 9);
        } else {
            a = in(random, 12, 49);
            b = in(random, 11, 29);
        }
        return new Draft(a + " × " + b + " = ？", String.valueOf(a * b), List.of(),
                "按位相乘再相加：" + a + " × " + b + " = " + a * b + "。建议列竖式检查进位。");
    }

    private Draft mixedOp(Random random, DifficultyLevel level) {
        if (level == DifficultyLevel.EASY) {
            int a = in(random, 2, 9);
            int b = in(random, 2, 5);
            int c = in(random, 1, 20);
            return new Draft(a + " × " + b + " + " + c + " = ？", String.valueOf(a * b + c), List.of(),
                    "先乘后加：" + a + " × " + b + " = " + a * b + "，" + a * b + " + " + c + " = "
                            + (a * b + c) + "。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            int a = in(random, 12, 40);
            int b = in(random, 12, 40);
            int c = in(random, 2, 9);
            int d = in(random, 1, 30);
            int value = (a + b) * c - d;
            return new Draft("(" + a + " + " + b + ") × " + c + " − " + d + " = ？", String.valueOf(value),
                    List.of(), "先算括号：" + (a + b) + " × " + c + " = " + (a + b) * c + "，再减 " + d
                            + "，得 " + value + "。");
        }
        int a = in(random, 3, 9);
        int b = in(random, 12, 30);
        int c = in(random, 2, 9);
        int d = in(random, 2, 9);
        int e = in(random, 1, 50);
        int value = a * b + c * d - e;
        return new Draft(a + " × " + b + " + " + c + " × " + d + " − " + e + " = ？", String.valueOf(value),
                List.of(), "先算两个乘法：" + a * b + " 与 " + c * d + "，相加再减 " + e + "，得 " + value + "。");
    }

    private Draft decimalOp(Random random, DifficultyLevel level) {
        if (level == DifficultyLevel.EASY) {
            int a = in(random, 1, 9);
            int b = in(random, 1, 9);
            double value = (a + b) / 10.0;
            return new Draft(oneDecimal(a) + " + " + oneDecimal(b) + " = ？", dec(value), List.of(),
                    "十分之一相加：" + (a + b) + " 个 0.1，就是 " + dec(value) + "。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            int a = in(random, 11, 29);
            int b = in(random, 2, 9);
            double value = a / 10.0 * b;
            return new Draft(oneDecimal(a) + " × " + b + " = ？", dec(value), List.of(),
                    "先按整数算 " + a + " × " + b + " = " + (a * b) + "，再点上小数点，得 " + dec(value) + "。");
        }
        int a = in(random, 2, 9);
        int b = in(random, 2, 9);
        double value = a * b / 100.0;
        return new Draft(oneDecimal(0, a) + " × " + oneDecimal(0, b) + " = ？", dec(value), List.of(),
                "小数乘法先算 " + a + " × " + b + " = " + (a * b) + "，两个因数共有两位小数，结果是 "
                        + dec(value) + "。");
    }

    private Draft factor(Random random, DifficultyLevel level) {
        int g = in(random, 2, 6);
        int m = coprimePartner(random, 2, 6, g);
        int n = coprimePartner(random, 2, 6, m * g);
        int a = g * m;
        int b = g * n;
        if (level == DifficultyLevel.EASY) {
            return new Draft(a + " 和 " + b + " 的最大公因数是多少？", String.valueOf(g), List.of(),
                    "两个数都含因数 " + g + "，且 " + m + " 与 " + n + " 互质，所以最大公因数是 " + g + "。");
        }
        int lcm = g * m * n;
        return new Draft(a + " 和 " + b + " 的最小公倍数是多少？", String.valueOf(lcm), List.of(),
                "最大公因数是 " + g + "，最小公倍数 = " + a + " × " + b + " ÷ " + g + " = " + lcm + "。");
    }

    private Draft area(Random random, DifficultyLevel level) {
        if (level == DifficultyLevel.EASY) {
            int a = in(random, 3, 12);
            int b = in(random, 2, 9);
            return new Draft("一个长方形长 " + a + " 厘米，宽 " + b + " 厘米，面积是多少平方厘米？",
                    String.valueOf(a * b), List.of(), "长方形面积 = 长 × 宽 = " + a + " × " + b + " = "
                            + a * b + " 平方厘米。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            int a = in(random, 4, 15);
            int b = in(random, 3, 12);
            return new Draft("一个长方形长 " + a + " 厘米，宽 " + b + " 厘米，周长是多少厘米？",
                    String.valueOf(2 * (a + b)), List.of(), "长方形周长 = (长 + 宽) × 2 = (" + a + " + " + b
                            + ") × 2 = " + 2 * (a + b) + " 厘米。");
        }
        int a = in(random, 2, 6) * 2;
        int b = in(random, 3, 9);
        int value = a * b / 2;
        return new Draft("一个三角形底 " + a + " 厘米，高 " + b + " 厘米，面积是多少平方厘米？",
                String.valueOf(value), List.of(), "三角形面积 = 底 × 高 ÷ 2 = " + a + " × " + b + " ÷ 2 = "
                        + value + " 平方厘米。");
    }

    private Draft fractionAdd(Random random, DifficultyLevel level) {
        if (level == DifficultyLevel.EASY) {
            int d = in(random, 4, 9);
            int a = in(random, 1, d - 2);
            int b = in(random, 1, d - 1 - a);
            String answer = fraction(a + b, d);
            return new Draft(a + "/" + d + " + " + b + "/" + d + " = ？", answer, List.of(),
                    "同分母分数相加，分母不变、分子相加：" + (a + b) + "/" + d + "，化简后是 " + answer + "。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            int b = in(random, 2, 9);
            int d = coprimePartner(random, 2, 9, b);
            int a = in(random, 1, b - 1);
            int c = in(random, 1, d - 1);
            int numerator = a * d + c * b;
            int denominator = b * d;
            String answer = fraction(numerator, denominator);
            return new Draft(a + "/" + b + " + " + c + "/" + d + " = ？", answer, List.of(),
                    "先通分到 " + denominator + "：" + (a * d) + "/" + denominator + " + " + (c * b) + "/"
                            + denominator + " = " + numerator + "/" + denominator + "，化简得 " + answer + "。");
        }
        int d = random.nextBoolean() ? 6 : 4;
        int b = random.nextBoolean() ? 9 : 8;
        int a = in(random, 1, d - 1);
        int c = in(random, 1, b - 1);
        int numerator = a * b + c * d;
        int denominator = d * b;
        String answer = fraction(numerator, denominator);
        return new Draft(a + "/" + d + " + " + c + "/" + b + " = ？", answer, List.of(),
                "两个分母 " + d + " 与 " + b + " 的最小公倍数是 " + denominator + "，通分后相加，结果是 "
                        + answer + "。");
    }

    private Draft percent(Random random, DifficultyLevel level) {
        if (level == DifficultyLevel.EASY) {
            int p = new int[] {10, 20, 25, 50}[random.nextInt(4)];
            int a = 20 * in(random, 2, 10);
            int value = a * p / 100;
            return new Draft(a + " 的 " + p + "% 是多少？", String.valueOf(value), List.of(),
                    "求一个数的百分之几用乘法：" + a + " × " + p + "% = " + a + " × " + (p / 100.0) + " = "
                            + value + "。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            int a = 10 * in(random, 8, 20);
            int x = in(random, 5, 9);
            int value = a * x / 10;
            return new Draft("一件商品原价 " + a + " 元，打 " + x + " 折后售价多少元？", String.valueOf(value),
                    List.of(), "打 " + x + " 折就是按原价的 " + x + "/10 出售：" + a + " × " + x + "/10 = " + value
                            + " 元。");
        }
        int a = 100 * in(random, 2, 10);
        int p = new int[] {5, 10, 15, 20}[random.nextInt(4)];
        int value = a * (100 + p) / 100;
        return new Draft("某校去年有学生 " + a + " 人，今年比去年增加了 " + p + "%，今年有多少人？",
                String.valueOf(value), List.of(), "增加后的数量 = " + a + " × (1 + " + p + "%) = " + value
                        + " 人。");
    }

    private Draft circle(Random random, DifficultyLevel level) {
        if (level == DifficultyLevel.EASY) {
            int r = in(random, 2, 9);
            double value = 2 * 3.14 * r;
            return new Draft("一个圆的半径是 " + r + " 厘米，它的周长是多少厘米？（π 取 3.14）", dec(value),
                    List.of(), "圆的周长 C = 2πr = 2 × 3.14 × " + r + " = " + dec(value) + " 厘米。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            int r = in(random, 2, 9);
            double value = 3.14 * r * r;
            return new Draft("一个圆的半径是 " + r + " 厘米，它的面积是多少平方厘米？（π 取 3.14）", dec(value),
                    List.of(), "圆的面积 S = πr² = 3.14 × " + r + " × " + r + " = " + dec(value) + " 平方厘米。");
        }
        int d = 2 * in(random, 5, 10);
        int r = d / 2;
        double value = 3.14 * r * r;
        return new Draft("一个圆的直径是 " + d + " 分米，它的面积是多少平方分米？（π 取 3.14）", dec(value),
                List.of(), "先求半径 r = " + d + " ÷ 2 = " + r + "，再算面积 3.14 × " + r + "² = " + dec(value)
                        + " 平方分米。");
    }

    // ------------------------------------------------------------------ 初中

    private Draft negAdd(Random random, DifficultyLevel level) {
        if (level == DifficultyLevel.EASY) {
            int a = in(random, 3, 12);
            int b = in(random, 1, a - 1);
            return new Draft(a + " + (−" + b + ") = ？", String.valueOf(a - b), List.of(),
                    "正数加负数等于做减法：" + a + " − " + b + " = " + (a - b) + "。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            int a = in(random, 3, 12);
            int b = in(random, 1, 15);
            return new Draft("(−" + a + ") + " + b + " = ？", String.valueOf(b - a), List.of(),
                    "异号两数相加，取绝对值较大的符号并用大绝对值减小绝对值：" + b + " − " + a + " = " + (b - a)
                            + "。");
        }
        int a = in(random, 3, 12);
        int b = in(random, 1, 12);
        return new Draft("(−" + a + ") − (−" + b + ") = ？", String.valueOf(b - a), List.of(),
                "减去一个数等于加上它的相反数：(−" + a + ") + " + b + " = " + (b - a) + "。");
    }

    private Draft linearEquation(Random random, DifficultyLevel level) {
        int x = in(random, -9, 9);
        int a = in(random, 2, 9);
        int c = in(random, 1, a - 1);
        int b = in(random, -10, 10);
        int d = (a - c) * x + b;
        String stem = "解方程：" + a + "x" + signed(b) + " = " + c + "x" + signed(d) + "，求 x。";
        return new Draft(stem, String.valueOf(x), List.of(),
                "移项：" + a + "x − " + c + "x = " + d + " − (" + b + ")，即 " + (a - c) + "x = " + ((a - c) * x)
                        + "，所以 x = " + x + "。");
    }

    private Draft linearSystem(Random random, DifficultyLevel level) {
        int x;
        int y;
        int a1;
        int b1;
        int a2;
        int b2;
        do {
            x = in(random, -6, 6);
            y = in(random, -6, 6);
            a1 = in(random, 1, 4);
            b1 = in(random, 1, 4);
            a2 = in(random, 1, 4);
            b2 = in(random, 1, 4);
        } while (a1 * b2 - a2 * b1 == 0);
        int c1 = a1 * x + b1 * y;
        int c2 = a2 * x + b2 * y;
        String stem = "解方程组：\n" + a1 + "x" + signed(b1) + "y = " + c1 + "\n" + a2 + "x" + signed(b2)
                + "y = " + c2 + "\n求 x 的值。";
        return new Draft(stem, String.valueOf(x), List.of(),
                "消元：把两式分别乘以合适的数再相减，消去 y，解得 x = " + x + "，y = " + y + "。");
    }

    private Draft quadratic(Random random, DifficultyLevel level) {
        int p = in(random, -7, 7);
        int q = in(random, -7, 7);
        while (q == p) {
            q = in(random, -7, 7);
        }
        int b = -(p + q);
        int c = p * q;
        String equation = "x²" + signedX(b) + signed(c) + " = 0";
        if (level == DifficultyLevel.EASY) {
            return new Draft("已知方程 " + equation + " 的两根为 x₁、x₂，求 x₁ + x₂。", String.valueOf(p + q),
                    List.of(), "由韦达定理 x₁ + x₂ = −b/a = " + (p + q) + "。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            return new Draft("已知方程 " + equation + " 的两根为 x₁、x₂，求 x₁ · x₂。", String.valueOf(c),
                    List.of(), "由韦达定理 x₁ · x₂ = c/a = " + c + "。");
        }
        return new Draft("解方程 " + equation + "，求较大的根。", String.valueOf(Math.max(p, q)), List.of(),
                "因式分解为 (x " + signed(-p) + ")(x " + signed(-q) + ") = 0，两根为 " + p + " 和 " + q
                        + "，较大的根是 " + Math.max(p, q) + "。");
    }

    private Draft probability(Random random, DifficultyLevel level) {
        int red = in(random, 2, 5);
        int blue = in(random, 2, 5);
        String answer = fraction(red, red + blue);
        return new Draft("袋子里有 " + red + " 个红球和 " + blue + " 个蓝球，除颜色外完全相同。随机摸出一个球，"
                + "摸到红球的概率是多少？", answer, List.of(),
                "一共有 " + (red + blue) + " 个球，红球 " + red + " 个，概率 = " + red + "/" + (red + blue)
                        + "，化简为 " + answer + "。");
    }

    private Draft trig(Random random, DifficultyLevel level) {
        String[][] table;
        if (level == DifficultyLevel.EASY) {
            table = new String[][] {{"sin30°", "1/2"}, {"cos60°", "1/2"}, {"tan45°", "1"}};
        } else if (level == DifficultyLevel.MEDIUM) {
            table = new String[][] {{"sin45°", "√2/2"}, {"cos45°", "√2/2"}, {"cos30°", "√3/2"}};
        } else {
            table = new String[][] {{"sin60°", "√3/2"}, {"tan60°", "√3"}, {"sin150°", "1/2"}};
        }
        String[] pick = table[random.nextInt(table.length)];
        return new Draft(pick[0] + " 的值是多少？", pick[1], List.of(),
                "这是特殊角的三角函数值，" + pick[0] + " = " + pick[1] + "。");
    }

    private Draft vector(Random random, DifficultyLevel level) {
        if (level == DifficultyLevel.EASY) {
            int x1 = in(random, -4, 4);
            int y1 = in(random, -4, 4);
            int x2 = in(random, -4, 4);
            int y2 = in(random, -4, 4);
            int dot = x1 * x2 + y1 * y2;
            return new Draft("已知向量 a = (" + x1 + ", " + y1 + ")，b = (" + x2 + ", " + y2 + ")，求 a · b。",
                    String.valueOf(dot), List.of(), "坐标形式的点积：x₁x₂ + y₁y₂ = " + (x1 * x2) + " + "
                            + (y1 * y2) + " = " + dot + "。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            int[][] triples = {{3, 4}, {6, 8}, {5, 12}, {8, 15}, {9, 12}};
            int[] triple = triples[random.nextInt(triples.length)];
            int norm = (int) Math.round(Math.hypot(triple[0], triple[1]));
            return new Draft("已知向量 a = (" + triple[0] + ", " + triple[1] + ")，求 |a|。", String.valueOf(norm),
                    List.of(), "|a| = √(x² + y²) = √(" + (triple[0] * triple[0]) + " + "
                            + (triple[1] * triple[1]) + ") = " + norm + "。");
        }
        int u = in(random, 2, 5);
        int v = in(random, 1, 5);
        int m = -v;
        return new Draft("已知向量 a = (" + u + ", m)，b = (" + v + ", " + u + ")，若 a ⊥ b，求 m。",
                String.valueOf(m), List.of(), "垂直即点积为 0：" + u + " × " + v + " + m × " + u
                        + " = 0，解得 m = " + m + "。");
    }

    // ------------------------------------------------------------------ 高中

    private Draft sequence(Random random, DifficultyLevel level) {
        int a1 = in(random, 1, 9);
        int d = in(random, 2, 6);
        if (level == DifficultyLevel.EASY) {
            int n = in(random, 5, 9);
            int value = a1 + (n - 1) * d;
            return new Draft("等差数列 {aₙ} 中，a₁ = " + a1 + "，公差 d = " + d + "，求 aₙ（n = " + n
                    + "）的值，即 a" + n + "。", String.valueOf(value), List.of(),
                    "a" + n + " = a₁ + (n − 1)d = " + a1 + " + " + (n - 1) + " × " + d + " = " + value + "。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            int n = in(random, 4, 6);
            int value = n * a1 + n * (n - 1) / 2 * d;
            return new Draft("等差数列 {aₙ} 中，a₁ = " + a1 + "，公差 d = " + d + "，求前 " + n + " 项和 S"
                    + n + "。", String.valueOf(value), List.of(),
                    "S" + n + " = " + n + "a₁ + " + n + "(" + n + " − 1)/2 · d = " + value + "。");
        }
        int third = a1 + 2 * d;
        int seventh = a1 + 6 * d;
        return new Draft("等差数列 {aₙ} 中，a₃ = " + third + "，a₇ = " + seventh + "，求公差 d。",
                String.valueOf(d), List.of(), "a₇ − a₃ = 4d，所以 d = (" + seventh + " − " + third + ") ÷ 4 = "
                        + d + "。");
    }

    private Draft derivative(Random random, DifficultyLevel level) {
        int a = in(random, 1, 3);
        int b = in(random, -3, 3);
        int c = in(random, -5, 5);
        int d = in(random, -5, 5);
        int x0 = in(random, -2, 2);
        int value = 3 * a * x0 * x0 + 2 * b * x0 + c;
        String stem = "设 f(x) = " + cubic(a, b, c, d) + "，求 f′(" + x0 + ")。";
        return new Draft(stem, String.valueOf(value), List.of(),
                "求导得 f′(x) = " + derivativeOf(a, b, c) + "，代入 x = " + x0 + " 得 " + value + "。");
    }

    private Draft complex(Random random, DifficultyLevel level) {
        int a = in(random, -4, 4);
        int b = in(random, -4, 4);
        int c = in(random, -4, 4);
        int d = in(random, -4, 4);
        if (level == DifficultyLevel.EASY) {
            return new Draft("已知复数 z₁ = " + complex(a, b) + "，z₂ = " + complex(c, d) + "，求 z₁ + z₂ 的实部。",
                    String.valueOf(a + c), List.of(), "实部与实部相加：(" + a + ") + (" + c + ") = " + (a + c)
                            + "。");
        }
        if (level == DifficultyLevel.MEDIUM) {
            int imaginary = a * d + b * c;
            return new Draft("已知复数 z₁ = " + complex(a, b) + "，z₂ = " + complex(c, d) + "，求 z₁ · z₂ 的虚部。",
                    String.valueOf(imaginary), List.of(),
                    "(a + bi)(c + di) = (ac − bd) + (ad + bc)i，虚部 = " + a + " × " + d + " + " + b + " × "
                            + c + " = " + imaginary + "。");
        }
        int[][] triples = {{3, 4}, {6, 8}, {5, 12}, {8, 15}};
        int[] triple = triples[random.nextInt(triples.length)];
        int norm = (int) Math.round(Math.hypot(triple[0], triple[1]));
        return new Draft("已知复数 z = " + complex(triple[0], triple[1]) + "，求 |z|。", String.valueOf(norm),
                List.of(), "|z| = √(a² + b²) = √(" + (triple[0] * triple[0]) + " + " + (triple[1] * triple[1])
                        + ") = " + norm + "。");
    }

    // ------------------------------------------------------------------ 工具

    private static int in(Random random, int lo, int hi) {
        return lo + random.nextInt(hi - lo + 1);
    }

    private static int coprimePartner(Random random, int lo, int hi, int other) {
        for (int attempt = 0; attempt < 40; attempt++) {
            int candidate = in(random, lo, hi);
            if (candidate != other && gcd(candidate, other) == 1) {
                return candidate;
            }
        }
        return lo == other ? hi : lo;
    }

    private static long gcd(long a, long b) {
        long x = Math.abs(a);
        long y = Math.abs(b);
        while (y != 0) {
            long t = x % y;
            x = y;
            y = t;
        }
        return x == 0 ? 1 : x;
    }

    private static String fraction(long numerator, long denominator) {
        long g = gcd(numerator, denominator);
        long n = numerator / g;
        long d = denominator / g;
        if (d == 1) {
            return String.valueOf(n);
        }
        return n + "/" + d;
    }

    private static String dec(double value) {
        BigDecimal scaled = BigDecimal.valueOf(value).setScale(DECIMAL_SCALE, RoundingMode.HALF_UP);
        return scaled.stripTrailingZeros().toPlainString();
    }

    private static String oneDecimal(int tenths) {
        return BigDecimal.valueOf(tenths).movePointLeft(1).toPlainString();
    }

    private static String oneDecimal(int whole, int tenths) {
        return whole + "." + tenths;
    }

    private static String signed(int value) {
        return (value >= 0 ? " + " : " − ") + Math.abs(value);
    }

    private static String signedX(int coefficient) {
        if (coefficient == 0) {
            return "";
        }
        String magnitude = Math.abs(coefficient) == 1 ? "" : String.valueOf(Math.abs(coefficient));
        return (coefficient > 0 ? " + " : " − ") + magnitude + "x";
    }

    private static String cubic(int a, int b, int c, int d) {
        StringBuilder sb = new StringBuilder();
        sb.append(a).append("x³");
        appendTerm(sb, b, "x²");
        appendTerm(sb, c, "x");
        appendTerm(sb, d, "");
        return sb.toString();
    }

    private static void appendTerm(StringBuilder sb, int coefficient, String unit) {
        if (coefficient == 0) {
            return;
        }
        String magnitude = Math.abs(coefficient) == 1 && !unit.isEmpty() ? "" : String.valueOf(Math.abs(coefficient));
        sb.append(coefficient > 0 ? " + " : " − ").append(magnitude).append(unit);
    }

    private static String derivativeOf(int a, int b, int c) {
        StringBuilder sb = new StringBuilder();
        sb.append(3 * a).append("x²");
        appendTerm(sb, 2 * b, "x");
        appendTerm(sb, c, "");
        return sb.toString();
    }

    private static String complex(int real, int imaginary) {
        StringBuilder sb = new StringBuilder();
        if (real != 0) {
            sb.append(real);
        }
        if (imaginary != 0) {
            if (sb.length() > 0) {
                sb.append(imaginary > 0 ? " + " : " − ");
            } else if (imaginary < 0) {
                sb.append("−");
            }
            int magnitude = Math.abs(imaginary);
            if (magnitude != 1) {
                sb.append(magnitude);
            }
            sb.append("i");
        }
        return sb.length() == 0 ? "0" : sb.toString();
    }

    private static String toJsonArray(List<String> values) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(values.get(i).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
        }
        return sb.append(']').toString();
    }

    /**
     * 生成器的单题草稿。
     *
     * @param stem    题干
     * @param answer  标准答案
     * @param aliases 同义答案
     * @param explain 解析
     * @author mathprobe
     */
    private record Draft(String stem, String answer, List<String> aliases, String explain) {
    }

    /**
     * 生成器家族。
     *
     * @param code   家族编码
     * @param grade  年级
     * @param kpCode 知识点
     * @param producer 生成函数
     * @author mathprobe
     */
    private record Family(String code, int grade, String kpCode, Producer producer) {
    }

    /**
     * 生成函数。
     *
     * @author mathprobe
     */
    @FunctionalInterface
    private interface Producer {
        Draft make(Random random, DifficultyLevel level);
    }
}

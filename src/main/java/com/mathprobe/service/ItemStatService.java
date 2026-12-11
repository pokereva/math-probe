package com.mathprobe.service;

import com.mathprobe.domain.model.ItemStat;
import com.mathprobe.mapper.ItemStatMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 题目曝光统计与在线校准。
 *
 * <p>为什么需要它：题库的难度参数是命题时估的，第一次大规模曝光后一定会有偏差。这里用"全体学生
 * 在这道题上的正确率"反推经验难度，取其与设计难度的差值，限幅 ±0.6 后作为选题时的难度偏移。
 * 只用真实作答数据修正，不让某一道题的偶然噪声把整个估计带偏。</p>
 *
 * <p>实现上，曝光次数少时用平滑收缩（曝光 20 次才拿到一半权重），并做指数滑动，避免单次翻转。</p>
 *
 * @author mathprobe
 */
@Service
public class ItemStatService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ItemStatService.class);

    /** 曝光 20 次时拿到一半修正权重。 */
    private static final double SHRINK = 20.0;

    /** 难度偏移上限，避免校准把题目推出可用区间。 */
    private static final double MAX_OFFSET = 0.6;

    /** 指数滑动系数。 */
    private static final double SMOOTHING = 0.15;

    private final ItemStatMapper itemStatMapper;

    private final Map<String, ItemStat> cache = new ConcurrentHashMap<>();

    private volatile boolean loaded;

    public ItemStatService(ItemStatMapper itemStatMapper) {
        this.itemStatMapper = itemStatMapper;
    }

    /**
     * 全部题目的难度偏移，供选题器使用。
     *
     * @return 题目编码 → 难度偏移
     */
    public Map<String, Double> offsets() {
        ensureLoaded();
        Map<String, Double> offsets = new HashMap<>(cache.size() * 2);
        for (ItemStat stat : cache.values()) {
            if (stat.getBOffset() != 0.0) {
                offsets.put(stat.getItemKey(), stat.getBOffset());
            }
        }
        return offsets;
    }

    /**
     * 记录一次作答并刷新该题的曝光统计。异常只记日志，绝不影响学生作答主流程。
     *
     * @param itemKey   题目编码
     * @param correct   是否答对
     * @param elapsedMs 作答耗时
     */
    public void observe(String itemKey, boolean correct, int elapsedMs) {
        if (itemKey == null || itemKey.isBlank()) {
            return;
        }
        ensureLoaded();
        ItemStat stat = cache.computeIfAbsent(itemKey, key -> {
            ItemStat created = new ItemStat();
            created.setItemKey(key);
            return created;
        });
        synchronized (stat) {
            stat.setExposure(stat.getExposure() + 1);
            if (correct) {
                stat.setCorrectCount(stat.getCorrectCount() + 1);
            }
            stat.setTotalTimeMs(stat.getTotalTimeMs() + Math.max(0, elapsedMs));
            stat.setBOffset(nextOffset(stat));
            stat.setUpdatedAt(LocalDateTime.now());
        }
        try {
            itemStatMapper.upsert(stat);
        } catch (RuntimeException ex) {
            LOGGER.debug("item stat upsert failed, item={}, cause={}", itemKey, ex.getMessage());
        }
    }

    private double nextOffset(ItemStat stat) {
        int exposure = Math.max(1, stat.getExposure());
        // 拉普拉斯平滑：样本少时经验正确率被拉向 0.5，修正自然减弱
        double empirical = (stat.getCorrectCount() + 1.0) / (exposure + 2.0);
        double target = -Math.log(empirical / (1.0 - empirical));
        target = Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, target))
                * Math.min(1.0, exposure / (exposure + SHRINK));
        double smoothed = stat.getBOffset() + SMOOTHING * (target - stat.getBOffset());
        return Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, smoothed));
    }

    private void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (this) {
            if (loaded) {
                return;
            }
            List<ItemStat> stats = itemStatMapper.findAll();
            for (ItemStat stat : stats) {
                cache.put(stat.getItemKey(), stat);
            }
            loaded = true;
        }
    }
}

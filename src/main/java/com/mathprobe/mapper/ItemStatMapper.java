package com.mathprobe.mapper;

import com.mathprobe.domain.model.ItemStat;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 题目统计仓储（在线校准）。
 *
 * @author mathprobe
 */
@Mapper
public interface ItemStatMapper {

    /**
     * 全部统计。
     *
     * @return 统计行
     */
    List<ItemStat> findAll();

    /**
     * 按主键查询。
     *
     * @param itemKey 题目编码
     * @return 统计行，不存在返回 null
     */
    ItemStat findById(@Param("itemKey") String itemKey);

    /**
     * 幂等写入（H2 MERGE；迁移 MySQL 时改为 INSERT ... ON DUPLICATE KEY UPDATE）。
     *
     * @param stat 统计行
     * @return 影响行数
     */
    int upsert(ItemStat stat);
}

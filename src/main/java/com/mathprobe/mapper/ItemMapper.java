package com.mathprobe.mapper;

import com.mathprobe.domain.model.Item;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 题目仓储。
 *
 * @author mathprobe
 */
@Mapper
public interface ItemMapper {

    /**
     * 幂等写入（按主键 merge）。
     *
     * @param item 题目
     * @return 影响行数
     */
    int upsert(Item item);

    /**
     * 统计题量。
     *
     * @return 题量
     */
    int countAll();

    /**
     * 按年级查询。
     *
     * @param grade 年级
     * @return 题目
     */
    List<Item> findByGrade(@Param("grade") int grade);

    /**
     * 查询全部。
     *
     * @return 题目
     */
    List<Item> findAll();
}

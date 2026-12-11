package com.mathprobe.mapper;

import com.mathprobe.domain.model.AssessmentSession;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 测评会话仓储。
 *
 * @author mathprobe
 */
@Mapper
public interface SessionMapper {

    /**
     * 新建会话，会回填自增主键。
     *
     * @param session 会话
     * @return 影响行数
     */
    int insert(AssessmentSession session);

    /**
     * 按主键查询。
     *
     * @param id 主键
     * @return 会话，不存在返回 null
     */
    AssessmentSession findById(@Param("id") Long id);

    /**
     * 更新能力估计与进度。
     *
     * @param session 会话
     * @return 影响行数
     */
    int updateProgress(AssessmentSession session);

    /**
     * 结束会话。
     *
     * @param session 会话
     * @return 影响行数
     */
    int finish(AssessmentSession session);

    /**
     * 某客户端的历史会话。
     *
     * @param clientId 客户端标识
     * @param offset   偏移
     * @param limit    条数
     * @return 会话列表
     */
    List<AssessmentSession> listByClient(@Param("clientId") String clientId, @Param("offset") int offset,
                                         @Param("limit") int limit);

    /**
     * 某客户端的会话总数。
     *
     * @param clientId 客户端标识
     * @return 总数
     */
    int countByClient(@Param("clientId") String clientId);
}

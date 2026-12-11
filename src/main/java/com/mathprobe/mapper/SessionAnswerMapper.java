package com.mathprobe.mapper;

import com.mathprobe.domain.model.SessionAnswer;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 作答记录仓储。
 *
 * @author mathprobe
 */
@Mapper
public interface SessionAnswerMapper {

    /**
     * 写入一条作答。
     *
     * @param answer 作答
     * @return 影响行数
     */
    int insert(SessionAnswer answer);

    /**
     * 按会话读取全部作答（按序号升序）。
     *
     * @param sessionId 会话主键
     * @return 作答列表
     */
    List<SessionAnswer> findBySession(@Param("sessionId") Long sessionId);

    /**
     * 幂等校验：该会话是否已有该序号的作答。
     *
     * @param sessionId 会话主键
     * @param seq       序号
     * @return 条数
     */
    int countBySessionAndSeq(@Param("sessionId") Long sessionId, @Param("seq") int seq);

    /**
     * 回填作答后的能力估计：能力需要综合整段历史才能算出，所以先落库再更新该字段。
     *
     * @param id         作答主键
     * @param thetaAfter 作答后的能力估计
     * @return 影响行数
     */
    int updateThetaAfter(@Param("id") Long id, @Param("thetaAfter") double thetaAfter);
}

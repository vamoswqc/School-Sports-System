package com.sports.modules.result.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.sports.modules.result.entity.CompetitionResult;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.sports.modules.result.vo.PublishedResultVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 比赛成绩 Mapper
 *
 * @author sports
 */
@Mapper
public interface CompetitionResultMapper extends BaseMapper<CompetitionResult> {
    String PUBLISHED_PROJECTS = """
            FROM result r
            JOIN event e ON e.id = r.event_id AND e.is_deleted = 0 AND e.status IN (3, 4)
            JOIN sport_item i ON i.id = r.sport_item_id AND i.event_id = e.id AND i.is_deleted = 0
            """;
    String PUBLISHED_RESULTS = " WHERE r.is_deleted = 0 AND r.published = 1 ";

    @Select("""
            WITH project_scores AS (
              SELECT e.id AS event_id, e.event_name, i.id AS sport_item_id, i.item_name AS sport_item_name,
                     e.start_date AS event_start_date, e.end_date AS event_end_date,
                     MAX(COALESCE(r.update_time, r.create_time)) OVER (PARTITION BY e.id, i.id) AS latest_time,
                     COUNT(*) OVER (PARTITION BY e.id, i.id) AS published_count,
                     CASE WHEN r.result_status = 'NORMAL' THEN r.score END AS best_score,
                     r.score_unit AS best_unit,
                     ROW_NUMBER() OVER (PARTITION BY e.id, i.id
                       ORDER BY (r.result_status != 'NORMAL'), (r.ranking IS NULL), r.ranking, r.id) AS row_no
            """ + PUBLISHED_PROJECTS + PUBLISHED_RESULTS + """
            ), publication_times AS (
              SELECT src.event_id, src.sport_item_id, MAX(log.create_time) AS published_at
              FROM result_change_log log
              JOIN result src ON src.id = log.result_id
              WHERE log.operation = 'PUBLISH'
              GROUP BY src.event_id, src.sport_item_id
            )
            SELECT p.event_id, p.event_name, p.sport_item_id, p.sport_item_name, p.published_count,
                   p.best_score, p.best_unit, p.event_start_date, p.event_end_date,
                   COALESCE(t.published_at, p.latest_time) AS published_at
            FROM project_scores p
            LEFT JOIN publication_times t ON t.event_id = p.event_id AND t.sport_item_id = p.sport_item_id
            WHERE p.row_no = 1
            ORDER BY COALESCE(t.published_at, p.event_end_date) DESC, p.event_id DESC, p.sport_item_id
            """)
    List<PublishedResultVO.Project> listPublishedProjects();

    @Select("""
            <script>
            SELECT CASE WHEN r.result_status = 'NORMAL' THEN r.ranking END AS ranking,
                   COALESCE(NULLIF(TRIM(reg.team_name), ''),
                       CONCAT(LEFT(NULLIF(TRIM(u.real_name), ''), 1), '**'), '选手') AS participant_name,
                   CASE WHEN r.result_status = 'NORMAL' THEN r.score END AS score,
                   r.score_unit AS unit, r.result_status,
                   CASE WHEN r.result_status = 'NORMAL' AND r.result_type = 'WIN_LOSS' THEN r.is_win END AS is_win,
                   <choose><when test="viewerId != null">(r.user_id = #{viewerId} OR EXISTS (
                       SELECT 1 FROM registration_member rm
                       WHERE rm.registration_id = reg.id AND rm.user_id = #{viewerId}
                   ))</when><otherwise>0</otherwise></choose> AS mine
            """ + PUBLISHED_PROJECTS + """
            LEFT JOIN registration reg ON reg.id = r.registration_id AND reg.is_deleted = 0
                AND reg.event_id = r.event_id AND reg.sport_item_id = r.sport_item_id AND reg.user_id = r.user_id
            LEFT JOIN sys_user u ON u.id = r.user_id AND u.is_deleted = 0
            WHERE r.is_deleted = 0 AND r.event_id = #{eventId} AND r.sport_item_id = #{sportItemId}
            <if test="!preview">AND r.published = 1</if>
            ORDER BY (r.ranking IS NULL OR r.result_status != 'NORMAL'), r.ranking, r.id
            </script>
            """)
    IPage<PublishedResultVO> pageLeaderboard(IPage<PublishedResultVO> page, @Param("eventId") Long eventId,
            @Param("sportItemId") Long sportItemId, @Param("viewerId") Long viewerId, @Param("preview") boolean preview);
}

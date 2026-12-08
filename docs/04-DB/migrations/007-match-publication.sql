ALTER TABLE sport_item ADD COLUMN requires_match TINYINT DEFAULT NULL COMMENT '是否需要对阵，NULL沿用项目分类与计分方式';
ALTER TABLE schedule ADD COLUMN matches_published TINYINT NOT NULL DEFAULT 0 COMMENT '本场对阵是否已公开';

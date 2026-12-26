-- V12: 教务处官网「通知公告」与「教务快讯」抓取来源（官方来源爬取后自动发布，供首页定时刷新展示）

UPDATE notice_source
SET name         = '教务处·通知公告',
    list_url     = 'https://jiaowu.hebeu.edu.cn/tzgg.htm',
    crawl_config = '{"autoApprove":true}'
WHERE list_url = 'https://jiaowu.hebeu.edu.cn/jxgg.htm';

INSERT INTO notice_source (name, category, list_url, crawl_config)
SELECT '教务处·教务快讯', 'JWC_NEWS', 'https://jiaowu.hebeu.edu.cn/jwkx.htm', '{"autoApprove":true}'
WHERE NOT EXISTS (SELECT 1 FROM notice_source WHERE list_url = 'https://jiaowu.hebeu.edu.cn/jwkx.htm');

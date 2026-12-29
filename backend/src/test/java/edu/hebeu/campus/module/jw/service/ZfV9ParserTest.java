package edu.hebeu.campus.module.jw.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZfV9ParserTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void parseWeekRangeHandlesRangeSingleOddEvenAndLists() {
        assertEquals(1, ZfV9Parser.parseWeekRange("1-16周")[0]);
        assertEquals(16, ZfV9Parser.parseWeekRange("1-16周")[1]);
        assertEquals(1, ZfV9Parser.parseWeekRange("1-8(单)")[0]);
        assertEquals(8, ZfV9Parser.parseWeekRange("1-8(单)")[1]);
        assertEquals(1, ZfV9Parser.parseWeekRange("1-4周,6-8周")[0]);
        assertEquals(8, ZfV9Parser.parseWeekRange("1-4周,6-8周")[1]);
        assertEquals(5, ZfV9Parser.parseWeekRange("5周")[0]);
        assertEquals(5, ZfV9Parser.parseWeekRange("5周")[1]);
        // 空值/无法解析回退 1-16
        assertEquals(1, ZfV9Parser.parseWeekRange(null)[0]);
        assertEquals(16, ZfV9Parser.parseWeekRange(null)[1]);
        assertEquals(16, ZfV9Parser.parseWeekRange("全周")[1]);
    }

    @Test
    void parseWeekTypeDetectsOddAndEven() {
        assertEquals("ODD", ZfV9Parser.parseWeekType("1-8(单)"));
        assertEquals("EVEN", ZfV9Parser.parseWeekType("2-16双周"));
        assertEquals("ALL", ZfV9Parser.parseWeekType("1-16周"));
        assertEquals("ALL", ZfV9Parser.parseWeekType(null));
    }

    @Test
    void parseSectionsHandlesJcsAndFallback() {
        assertEquals(1, ZfV9Parser.parseSections("1-2", null)[0]);
        assertEquals(2, ZfV9Parser.parseSections("1-2", null)[1]);
        assertEquals(3, ZfV9Parser.parseSections("3,4,5", null)[0]);
        assertEquals(5, ZfV9Parser.parseSections("3,4,5", null)[1]);
        assertEquals(1, ZfV9Parser.parseSections(null, "1-2节")[0]);
        assertEquals(2, ZfV9Parser.parseSections(null, "1-2节")[1]);
        assertEquals(1, ZfV9Parser.parseSections(null, null)[0]);
        assertEquals(2, ZfV9Parser.parseSections(null, null)[1]);
    }

    @Test
    void parseTimetableMapsFieldsAndSkipsInvalidRows() throws Exception {
        String json = """
                {
                  "xsxx": {"XM": "张三"},
                  "kbList": [
                    {"kcmc": "数据结构", "xm": "王老师", "cdmc": "J01西106", "day": "1", "jcs": "1-2",
                     "zcd": "1-16周", "xf": "4.0", "khfsmc": "考试", "kcxszc": "4", "jxb_id": "J001", "kch_id": "C001"},
                    {"kcmc": "算法设计与分析", "xm": "赵老师", "cdmc": "J01西108", "day": 5, "jcs": "7-8",
                     "zcd": "1-8(单)", "xf": 2, "khfsmc": "考查", "kcxszc": "4", "jxb_id": "J002", "kch_id": "C002"},
                    {"kcmc": "", "day": "1", "jcs": "1-2"},
                    {"kcmc": "无星期课程", "day": "", "jcs": "1-2"},
                    {"kcmc": "无节次回退", "xm": "李老师", "cdmc": "J02", "day": "2", "zcd": "", "xf": "1.5", "khfsmc": "其他"}
                  ]
                }
                """;
        List<JwCourse> courses = ZfV9Parser.parseTimetable(mapper.readTree(json));

        assertEquals(3, courses.size());
        JwCourse first = courses.get(0);
        assertEquals("数据结构", first.name());
        assertEquals("王老师", first.teacher());
        assertEquals("J01西106", first.location());
        assertEquals(1, first.weekday());
        assertEquals(1, first.startSection());
        assertEquals(2, first.endSection());
        assertEquals(1, first.startWeek());
        assertEquals(16, first.endWeek());
        assertEquals("ALL", first.weekType());
        assertEquals(new BigDecimal("4.00"), first.credit());
        assertEquals("EXAM", first.assessmentType());
        assertEquals(64, first.hours());
        assertTrue(first.jwId().startsWith("zf-course-"));

        JwCourse second = courses.get(1);
        assertEquals("ODD", second.weekType());
        assertEquals("ASSESS", second.assessmentType());
        assertEquals(8, second.endWeek());
        assertEquals(32, second.hours());

        JwCourse third = courses.get(2);
        assertEquals(1, third.startSection());
        assertEquals(2, third.endSection());
        assertEquals("OTHER", third.assessmentType());
        assertEquals(16, third.endWeek());
    }

    @Test
    void parseTimetablePrefersXqjOverDateDayFromRealResponse() throws Exception {
        // 真实正方返回同时含 xqj（星期几）与 day（日期中的"日"，如 26），必须用 xqj
        String json = """
                {"kbList": [
                  {"kcmc": "自然语言处理", "xm": "杜胜雪", "cdmc": "J01东526", "xqj": "1", "day": "26",
                   "xqjmc": "星期一", "jcs": "5-6", "zcd": "1-4周", "xf": "2", "khfsmc": "考查",
                   "kcxszc": "理论:18,实验:14", "jxb_id": "J001", "kch_id": "C001"},
                  {"kcmc": "深度学习", "xm": "苗长胜", "cdmc": "未排地点", "xqj": "2", "day": "26",
                   "jcs": "9-10", "zcd": "第5周", "khfsmc": "未安排", "jxb_id": "J002", "kch_id": "C002"}
                ]}
                """;
        List<JwCourse> courses = ZfV9Parser.parseTimetable(mapper.readTree(json));

        assertEquals(2, courses.size());
        JwCourse first = courses.get(0);
        assertEquals("自然语言处理", first.name());
        assertEquals(1, first.weekday());
        assertEquals(5, first.startSection());
        assertEquals(6, first.endSection());
        assertEquals("ASSESS", first.assessmentType());
        JwCourse second = courses.get(1);
        assertEquals("深度学习", second.name());
        assertEquals(2, second.weekday());
        assertEquals(9, second.startSection());
        assertEquals(10, second.endSection());
        assertEquals(5, second.startWeek());
        assertEquals(5, second.endWeek());
        assertEquals("未排地点", second.location());
    }

    @Test
    void parseExamTimeSupportsRealParenthesizedFormat() {
        LocalDateTime[] time = ZfV9Parser.parseExamTime("2026-09-08(14:00-15:50)");
        assertNotNull(time);
        assertEquals(LocalDateTime.of(2026, 9, 8, 14, 0), time[0]);
        assertEquals(LocalDateTime.of(2026, 9, 8, 15, 50), time[1]);
    }

    @Test
    void parseExamsHandlesRealResponseAndDropsPlaceholderAbbreviation() throws Exception {
        String json = """
                {"items": [
                  {"xh_id": "230210207", "kcmc": "计算机网络", "ksmc": "（新校区）2026-2027第一学期补考",
                   "kssj": "2026-09-08(14:00-15:50)", "cdmc": "J01西106", "cdjc": "无简称",
                   "kch": "F021042151", "xnm": "2026", "xqm": "3"}
                ]}
                """;
        List<JwExam> exams = ZfV9Parser.parseExams(mapper.readTree(json));

        assertEquals(1, exams.size());
        JwExam exam = exams.get(0);
        assertEquals("计算机网络 补考", exam.title());
        assertEquals("MAKEUP", exam.eventType());
        assertEquals("J01西106", exam.location());
        assertEquals(LocalDateTime.of(2026, 9, 8, 14, 0), exam.startTime());
        assertEquals(LocalDateTime.of(2026, 9, 8, 15, 50), exam.endTime());
    }

    @Test
    void parseTimetableReturnsEmptyForMissingList() throws Exception {
        assertTrue(ZfV9Parser.parseTimetable(mapper.readTree("{}")).isEmpty());
        assertTrue(ZfV9Parser.parseTimetable(null).isEmpty());
    }

    @Test
    void parseExamTimeVariants() {
        LocalDateTime[] a = ZfV9Parser.parseExamTime("2027-01-10 09:00-11:00");
        assertNotNull(a);
        assertEquals(LocalDateTime.of(2027, 1, 10, 9, 0), a[0]);
        assertEquals(LocalDateTime.of(2027, 1, 10, 11, 0), a[1]);

        LocalDateTime[] b = ZfV9Parser.parseExamTime("2027年1月10日 09:00~11:30");
        assertNotNull(b);
        assertEquals(LocalDateTime.of(2027, 1, 10, 9, 0), b[0]);
        assertEquals(LocalDateTime.of(2027, 1, 10, 11, 30), b[1]);

        LocalDateTime[] c = ZfV9Parser.parseExamTime("2027-01-10 14:00");
        assertNotNull(c);
        assertEquals(LocalDateTime.of(2027, 1, 10, 14, 0), c[0]);
        assertEquals(LocalDateTime.of(2027, 1, 10, 16, 0), c[1]);

        assertNull(ZfV9Parser.parseExamTime("待定"));
        assertNull(ZfV9Parser.parseExamTime(null));
        assertNull(ZfV9Parser.parseExamTime("2027-01-10 11:00-09:00"));
    }

    @Test
    void parseExamsIdentifiesMakeupAndBuildsTitle() throws Exception {
        String json = """
                {"items": [
                  {"kcmc": "数据结构", "ksmc": "2026-2027-1 期末考试", "kssj": "2027-01-10 09:00-11:00",
                   "cdmc": "J01西106", "cdjc": "第2场", "kch": "C001"},
                  {"kcmc": "高等数学", "ksmc": "2026-2027-1 补考", "kssj": "2027-02-20 14:30-16:30",
                   "cdmc": "J01西101", "cdjc": "", "kch": "C003"},
                  {"kcmc": "已含考试名 考试", "kssj": "2027-01-12 09:00-11:00", "cdbh": "J02-203"},
                  {"kcmc": "时间无法解析", "kssj": "另行通知", "cdmc": "J01"},
                  {"kcmc": "", "ksmc": "", "kssj": "2027-01-10 09:00-11:00"}
                ]}
                """;
        List<JwExam> exams = ZfV9Parser.parseExams(mapper.readTree(json));

        assertEquals(3, exams.size());
        JwExam first = exams.get(0);
        assertEquals("数据结构 期末考试", first.title());
        assertEquals("EXAM", first.eventType());
        assertEquals("J01西106 第2场", first.location());
        assertEquals(LocalDateTime.of(2027, 1, 10, 9, 0), first.startTime());
        assertTrue(first.jwId().startsWith("zf-exam-"));
        assertTrue(first.remark().contains("正方教务导入"));

        JwExam second = exams.get(1);
        assertEquals("高等数学 补考", second.title());
        assertEquals("MAKEUP", second.eventType());
        assertEquals("J01西101", second.location());

        assertEquals("已含考试名 考试", exams.get(2).title());
        assertEquals("J02-203", exams.get(2).location());

        // 两次解析同一数据 jwId 稳定（幂等导入）
        assertEquals(first.jwId(), ZfV9Parser.parseExams(mapper.readTree(json)).get(0).jwId());
    }

    @Test
    void parseGradesMapsFieldsAndTermName() throws Exception {
        JsonNode root = mapper.readTree("""
                {"items": [
                  {"kcmc": "数据结构", "xf": "4.0", "cj": "92", "jd": "4.2", "kcxzmc": "专业必修", "kch": "C001"},
                  {"kcmc": "计算机网络", "xf": 3, "cj": "优秀", "jd": "4.5", "kclbmc": "专业选修",
                   "xnmc": "2026-2027", "xqmc": "第一学期", "kch": "C002"},
                  {"kcmc": "", "cj": "90"}
                ]}
                """);

        List<JwGrade> grades = ZfV9Parser.parseGrades(root, 2026, 3);

        assertEquals(2, grades.size());
        JwGrade first = grades.get(0);
        assertEquals("数据结构", first.courseName());
        assertEquals(0, new BigDecimal("4.0").compareTo(first.credit()));
        assertEquals("92", first.score());
        assertEquals("4.2", first.gpa());
        assertEquals("专业必修", first.courseType());
        assertEquals("2026-2027 第一学期", first.termName());
        assertEquals("计算机网络", grades.get(1).courseName());
        assertEquals("2026-2027 第一学期", grades.get(1).termName());
        assertTrue(first.jwId().startsWith("zf-grade-"));

        // 非 items 结构返回空
        assertTrue(ZfV9Parser.parseGrades(mapper.readTree("{\"x\":1}"), 2026, 3).isEmpty());
    }

    @Test
    void termNameVariants() {
        assertEquals("2026-2027 第一学期", ZfV9Parser.termName(2026, 3));
        assertEquals("2026-2027 第二学期", ZfV9Parser.termName(2026, 12));
        assertEquals("2026-2027 第三学期", ZfV9Parser.termName(2026, 16));
        assertEquals("2026-2027 学年", ZfV9Parser.termName(2026, null));
        assertEquals("", ZfV9Parser.termName(null, 3));
    }

    @Test
    void parsesStudentProfileFromInfoPage() {
        String html = """
                <html><body>
                <div class="form-group"><label class="control-label">学号：</label><div><p class="form-control-static">230210207</p></div></div>
                <div class="form-group"><label class="control-label">姓名：</label><div><p class="form-control-static">陈智</p></div></div>
                <div class="form-group"><label class="control-label">年级：</label><div id="col_njdm_id"><p class="form-control-static"> 2023 </p></div></div>
                <div class="form-group"><label class="control-label">学院名称：</label><div id="col_jg_id"><p class="form-control-static"> 信息与电气工程学院 </p></div></div>
                <div class="form-group"><label class="control-label">专业名称：</label><div id="col_zyh_id"><p class="form-control-static"> 计算机科学与技术(021) </p></div></div>
                <div class="form-group"><label class="control-label">班级名称：</label><div id="col_bh_id"><p class="form-control-static"> 计算机2302 </p></div></div>
                <div class="form-group"><label class="control-label">性别：</label><div id="col_xbm"><p class="form-control-static"> 男 </p></div></div>
                <div class="form-group"><label class="control-label">民族：</label><div id="col_mzm"><p class="form-control-static"> 汉族 </p></div></div>
                <div class="form-group"><label class="control-label">政治面貌：</label><div id="col_zzmmm"><p class="form-control-static"> 群众 </p></div></div>
                </body></html>
                """;

        var profile = ZfV9Parser.parseStudentProfile(html);

        assertEquals("230210207", profile.studentNo());
        assertEquals("陈智", profile.name());
        assertEquals("信息与电气工程学院", profile.college());
        assertEquals("计算机科学与技术", profile.major());
        assertEquals("计算机2302", profile.className());
        assertEquals("2023", profile.grade());
        assertEquals("男", profile.gender());
        assertEquals("汉族", profile.nation());
        assertEquals("群众", profile.politicalStatus());

        var empty = ZfV9Parser.parseStudentProfile("");
        assertNull(empty.name());
    }
}

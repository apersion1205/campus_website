package edu.hebeu.campus.module.jw.service;

import com.fasterxml.jackson.databind.JsonNode;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwCourse;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwExam;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwGrade;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwStudentProfile;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 正方 V9 教务接口 JSON 解析（纯函数，便于单元测试）。
 * 字段名依据 docs/教务接口备忘.md；所有字段均做空值与格式兜底，解析失败的单条记录会被跳过而不是抛异常。
 */
public final class ZfV9Parser {

    private static final Pattern RANGE = Pattern.compile("(\\d{1,2})\\s*[-~－—]\\s*(\\d{1,2})");
    private static final Pattern NUMBER = Pattern.compile("\\d{1,3}");
    // 真实正方 kssj 形如 "2026-09-08(14:00-15:50)"，兼容空格、括号、中文日期等写法
    private static final Pattern EXAM_TIME_FULL = Pattern.compile(
            "(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})日?\\s*[（(]?\\s*(\\d{1,2})[:：时](\\d{2})\\s*(?:[-~－—至到]\\s*(\\d{1,2})[:：时](\\d{2}))?");
    private static final Pattern EXAM_TIME_ONLY_TIME = Pattern.compile(
            "(\\d{1,2})[:：](\\d{2})\\s*[-~－—至到]\\s*(\\d{1,2})[:：](\\d{2})");

    private ZfV9Parser() {
    }

    // ---------- 课表 ----------

    public static List<JwCourse> parseTimetable(JsonNode root) {
        List<JwCourse> result = new ArrayList<>();
        if (root == null) {
            return result;
        }
        JsonNode list = root.path("kbList");
        if (!list.isArray()) {
            return result;
        }
        for (JsonNode item : list) {
            String name = text(item, "kcmc");
            if (name == null) {
                continue;
            }
            String teacher = text(item, "xm", "jsxm");
            String location = text(item, "cdmc");
            Integer weekday = parseWeekday(item);
            if (weekday == null || weekday < 1 || weekday > 7) {
                continue;
            }
            int[] sections = parseSections(text(item, "jcs"), text(item, "jc"));
            String zcd = text(item, "zcd");
            int[] weeks = parseWeekRange(zcd);
            String weekType = parseWeekType(zcd);
            BigDecimal credit = toDecimal(text(item, "xf"));
            String assessment = mapAssessment(text(item, "khfsmc"));
            Integer hours = parseHours(text(item, "kcxszc", "zxs"), weeks);
            String jxbId = text(item, "jxb_id", "jxbmc");
            String kch = text(item, "kch_id", "kch");
            String jwId = "zf-course-" + hash16(name + "|" + nullToEmpty(jxbId) + "|" + nullToEmpty(kch) + "|"
                    + weekday + "|" + sections[0] + "-" + sections[1] + "|" + nullToEmpty(zcd));
            result.add(new JwCourse(jwId, name, teacher, location, weekday, sections[0], sections[1],
                    weeks[0], weeks[1], weekType, credit, assessment, hours));
        }
        return result;
    }

    /**
     * 解析星期几：真实正方课表返回 xqj（1-7，星期几）与 day（日期中的"日"，如 26，不是星期）。
     * 优先 xqj，其次 xqjmc（"星期一"），最后才兼容旧格式的 day（仅当取值在 1-7 之间）。
     */
    public static Integer parseWeekday(JsonNode item) {
        Integer weekday = toInt(text(item, "xqj"));
        if (weekday != null && weekday >= 1 && weekday <= 7) {
            return weekday;
        }
        String name = text(item, "xqjmc");
        if (name != null) {
            Integer fromName = weekdayFromName(name);
            if (fromName != null) {
                return fromName;
            }
        }
        Integer day = toInt(text(item, "day"));
        return day != null && day >= 1 && day <= 7 ? day : null;
    }

    private static Integer weekdayFromName(String name) {
        String[] names = {"一", "二", "三", "四", "五", "六", "日"};
        for (int i = 0; i < names.length; i++) {
            if (name.contains(names[i]) || name.contains(String.valueOf(i + 1))) {
                return i + 1;
            }
        }
        return null;
    }

    /** 解析周次文本，如 "1-16周"、"1-8(单)"、"1-4周,6-8周"、"第5周"；无法解析时回退 1-16 周 */
    public static int[] parseWeekRange(String zcd) {
        int start = 1;
        int end = 16;
        if (zcd == null || zcd.isBlank()) {
            return new int[]{start, end};
        }
        boolean found = false;
        Matcher range = RANGE.matcher(zcd);
        while (range.find()) {
            int a = Integer.parseInt(range.group(1));
            int b = Integer.parseInt(range.group(2));
            if (!found) {
                start = a;
                end = b;
                found = true;
            } else {
                start = Math.min(start, a);
                end = Math.max(end, b);
            }
        }
        if (!found) {
            Matcher single = NUMBER.matcher(zcd);
            while (single.find()) {
                int v = Integer.parseInt(single.group());
                if (v < 1 || v > 30) {
                    continue;
                }
                if (!found) {
                    start = v;
                    end = v;
                    found = true;
                } else {
                    start = Math.min(start, v);
                    end = Math.max(end, v);
                }
            }
        }
        if (!found) {
            start = 1;
            end = 16;
        }
        if (end < start) {
            end = start;
        }
        return new int[]{start, end};
    }

    /** 单双周：文本包含"单"为 ODD，包含"双"为 EVEN，否则 ALL */
    public static String parseWeekType(String zcd) {
        if (zcd == null) {
            return "ALL";
        }
        if (zcd.contains("单")) {
            return "ODD";
        }
        if (zcd.contains("双")) {
            return "EVEN";
        }
        return "ALL";
    }

    /** 解析节次：优先 jcs（如 "1-2"、"1,2,3"），回退 jc（如 "1-2节"）；无法解析时回退 1-2 节 */
    public static int[] parseSections(String jcs, String jc) {
        for (String source : new String[]{jcs, jc}) {
            if (source == null || source.isBlank()) {
                continue;
            }
            Matcher m = NUMBER.matcher(source);
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            while (m.find()) {
                int v = Integer.parseInt(m.group());
                if (v <= 0 || v > 14) {
                    continue;
                }
                min = Math.min(min, v);
                max = Math.max(max, v);
            }
            if (max >= min) {
                return new int[]{min, max};
            }
        }
        return new int[]{1, 2};
    }

    private static String mapAssessment(String khfsmc) {
        if (khfsmc == null) {
            return "UNDECIDED";
        }
        if (khfsmc.contains("考试")) {
            return "EXAM";
        }
        if (khfsmc.contains("考查")) {
            return "ASSESS";
        }
        return khfsmc.isBlank() ? "UNDECIDED" : "OTHER";
    }

    private static Integer parseHours(String kcxszc, int[] weeks) {
        if (kcxszc == null) {
            return null;
        }
        Matcher m = NUMBER.matcher(kcxszc);
        if (!m.find()) {
            return null;
        }
        int weekly = Integer.parseInt(m.group());
        int weekCount = Math.max(1, weeks[1] - weeks[0] + 1);
        return weekly * weekCount;
    }

    // ---------- 考试安排 ----------

    public static List<JwExam> parseExams(JsonNode root) {
        List<JwExam> result = new ArrayList<>();
        if (root == null) {
            return result;
        }
        JsonNode items = root.path("items");
        if (!items.isArray()) {
            return result;
        }
        for (JsonNode item : items) {
            String kcmc = text(item, "kcmc");
            String ksmc = text(item, "ksmc");
            String kssj = text(item, "kssj");
            if ((kcmc == null && ksmc == null) || kssj == null) {
                continue;
            }
            LocalDateTime[] time = parseExamTime(kssj);
            if (time == null) {
                continue;
            }
            String courseName = kcmc != null ? kcmc : ksmc;
            boolean makeup = (ksmc != null && ksmc.contains("补考")) || courseName.contains("补考");
            String title;
            if (courseName.contains("考试") || courseName.contains("补考")) {
                title = courseName;
            } else {
                title = courseName + (makeup ? " 补考" : " 期末考试");
            }
            String cdmc = text(item, "cdmc");
            String cdbh = text(item, "cdbh");
            String cdjc = text(item, "cdjc");
            if ("无简称".equals(cdjc)) {
                cdjc = null;
            }
            String location = joinNonBlank(" ", cdmc != null ? cdmc : cdbh, cdmc != null ? cdjc : null);
            String jwId = "zf-exam-" + hash16(courseName + "|" + kssj + "|" + nullToEmpty(location));
            String remark = ksmc != null ? "正方教务导入：" + ksmc : "正方教务导入";
            result.add(new JwExam(jwId, title, makeup ? "MAKEUP" : "EXAM", time[0], time[1], location, remark));
        }
        return result;
    }

    /**
     * 解析考试成绩时间文本，如 "2027-01-10 09:00-11:00"、"2027年1月10日 09:00~11:00"；
     * 仅有开始时间时默认时长 2 小时。无法解析返回 null。
     */
    public static LocalDateTime[] parseExamTime(String kssj) {
        if (kssj == null || kssj.isBlank()) {
            return null;
        }
        String normalized = kssj.trim()
                .replace('：', ':')
                .replace('（', '(')
                .replace('）', ')');
        Matcher m = EXAM_TIME_FULL.matcher(normalized);
        if (!m.find()) {
            return null;
        }
        try {
            int year = Integer.parseInt(m.group(1));
            int month = Integer.parseInt(m.group(2));
            int day = Integer.parseInt(m.group(3));
            int sh = Integer.parseInt(m.group(4));
            int sm = Integer.parseInt(m.group(5));
            LocalDateTime start = LocalDateTime.of(year, month, day, sh, sm);
            LocalDateTime end;
            if (m.group(6) != null && m.group(7) != null) {
                int eh = Integer.parseInt(m.group(6));
                int em = Integer.parseInt(m.group(7));
                end = LocalDateTime.of(year, month, day, eh, em);
            } else {
                end = start.plusHours(2);
            }
            if (!end.isAfter(start)) {
                return null;
            }
            return new LocalDateTime[]{start, end};
        } catch (Exception ex) {
            return null;
        }
    }

    // ---------- 成绩 ----------

    public static List<JwGrade> parseGrades(JsonNode root, Integer xnm, Integer xqm) {
        List<JwGrade> result = new ArrayList<>();
        if (root == null) {
            return result;
        }
        JsonNode items = root.path("items");
        if (!items.isArray()) {
            return result;
        }
        String fallbackTerm = termName(xnm, xqm);
        for (JsonNode item : items) {
            String kcmc = text(item, "kcmc");
            if (kcmc == null) {
                continue;
            }
            BigDecimal credit = toDecimal(text(item, "xf", "kcfz"));
            String score = text(item, "cj", "zcj", "cj1");
            String gpa = text(item, "jd", "gpa");
            String courseType = text(item, "kcxzmc", "kclbmc", "kcxzm");
            String xnmc = text(item, "xnmc");
            String xqmc = text(item, "xqmc");
            String term;
            if (xnmc != null || xqmc != null) {
                term = joinNonBlank(" ", xnmc, xqmc);
            } else {
                term = fallbackTerm;
            }
            String kch = text(item, "kch_id", "kch");
            String jwId = "zf-grade-" + hash16(kcmc + "|" + nullToEmpty(kch) + "|" + nullToEmpty(term));
            result.add(new JwGrade(jwId, kcmc, credit, score, gpa, term, courseType));
        }
        return result;
    }

    // ---------- 通用辅助 ----------

    public static String termName(Integer xnm, Integer xqm) {
        if (xnm == null) {
            return "";
        }
        if (xqm == null) {
            return xnm + "-" + (xnm + 1) + " 学年";
        }
        String semester = switch (xqm) {
            case 3 -> "第一学期";
            case 12 -> "第二学期";
            case 16 -> "第三学期";
            default -> "第" + xqm + "学期";
        };
        return xnm + "-" + (xnm + 1) + " " + semester;
    }

    private static String text(JsonNode node, String... fields) {
        if (node == null) {
            return null;
        }
        for (String field : fields) {
            JsonNode value = node.get(field);
            if (value != null && !value.isNull()) {
                String s = value.asText("").trim();
                if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) {
                    return s;
                }
            }
        }
        return null;
    }

    private static Integer toInt(String text) {
        if (text == null) {
            return null;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException ex) {
            Matcher m = NUMBER.matcher(text);
            return m.find() ? Integer.parseInt(m.group()) : null;
        }
    }

    private static BigDecimal toDecimal(String text) {
        if (text == null) {
            return null;
        }
        Matcher m = Pattern.compile("\\d+(?:\\.\\d+)?").matcher(text);
        if (!m.find()) {
            return null;
        }
        try {
            return new BigDecimal(m.group()).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String joinNonBlank(String sep, String... values) {
        StringBuilder sb = new StringBuilder();
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                if (sb.length() > 0) {
                    sb.append(sep);
                }
                sb.append(v.trim());
            }
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    // ---------- 学籍信息 ----------

    private static final Pattern MAJOR_CODE_SUFFIX = Pattern.compile("\\s*[（(][^()（）]*[)）]\\s*$");

    /**
     * 解析正方「学生个人信息」页面（/xsxxxggl/xsgrxxwh_cxXsgrxx.html?gnmkdm=N100808）：
     * 提取姓名、学号、学院、专业（去除末尾专业代码）、班级、年级、性别、民族、政治面貌。
     */
    public static JwStudentProfile parseStudentProfile(String html) {
        if (html == null || html.isBlank()) {
            return new JwStudentProfile(null, null, null, null, null, null, null, null, null);
        }
        Document doc = Jsoup.parse(html);
        String studentNo = firstNonBlank(byId(doc, "col_xh_id"), fieldByLabel(doc, "学号"), fieldByLabel(doc, "学号/工号"));
        String name = firstNonBlank(fieldByLabel(doc, "姓名"), byId(doc, "col_xm"));
        String college = firstNonBlank(byId(doc, "col_jg_id"), fieldByLabel(doc, "学院名称"), fieldByLabel(doc, "学院"));
        String majorRaw = firstNonBlank(byId(doc, "col_zyh_id"), fieldByLabel(doc, "专业名称"), fieldByLabel(doc, "专业"));
        String major = majorRaw == null ? null : MAJOR_CODE_SUFFIX.matcher(majorRaw).replaceFirst("").trim();
        String className = firstNonBlank(byId(doc, "col_bh_id"), fieldByLabel(doc, "班级名称"), fieldByLabel(doc, "班级"));
        String grade = firstNonBlank(byId(doc, "col_njdm_id"), fieldByLabel(doc, "年级"));
        String gender = firstNonBlank(byId(doc, "col_xbm"), fieldByLabel(doc, "性别"));
        String nation = firstNonBlank(byId(doc, "col_mzm"), fieldByLabel(doc, "民族"));
        String political = firstNonBlank(byId(doc, "col_zzmmm"), fieldByLabel(doc, "政治面貌"));
        return new JwStudentProfile(studentNo, name, college, major, className, grade, gender, nation, political);
    }

    private static String fieldByLabel(Document doc, String labelText) {
        for (Element group : doc.select("div.form-group")) {
            Element label = group.selectFirst("label");
            if (label == null) {
                continue;
            }
            String text = label.text().replaceAll("[：:\\s]", "");
            if (labelText.equals(text)) {
                Element value = group.selectFirst("p.form-control-static");
                if (value != null) {
                    String v = value.text().trim();
                    if (!v.isEmpty()) {
                        return v;
                    }
                }
            }
        }
        return null;
    }

    private static String byId(Document doc, String id) {
        Element p = doc.selectFirst("#" + id + " p.form-control-static");
        if (p == null) {
            p = doc.selectFirst("#" + id);
        }
        if (p == null) {
            return null;
        }
        String value = p.text().trim();
        return value.isEmpty() ? null : value;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    static String hash16(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 16);
        } catch (Exception ex) {
            return Integer.toHexString(input.hashCode());
        }
    }
}

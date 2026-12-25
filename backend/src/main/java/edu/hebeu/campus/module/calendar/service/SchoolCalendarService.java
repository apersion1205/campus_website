package edu.hebeu.campus.module.calendar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.calendar.dto.CalendarDtos.HolidayItem;
import edu.hebeu.campus.module.calendar.entity.SchoolCalendar;
import edu.hebeu.campus.module.calendar.mapper.SchoolCalendarMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class SchoolCalendarService {

    private final SchoolCalendarMapper mapper;

    public SchoolCalendarService(SchoolCalendarMapper mapper) {
        this.mapper = mapper;
    }

    public List<SchoolCalendar> listRange(LocalDate start, LocalDate end) {
        return mapper.selectList(Wrappers.<SchoolCalendar>lambdaQuery()
                .between(SchoolCalendar::getDate, start, end)
                .orderByAsc(SchoolCalendar::getDate));
    }

    @Transactional
    public int batchUpsert(List<HolidayItem> items, Long operatorId) {
        for (HolidayItem item : items) {
            SchoolCalendar existing = mapper.selectOne(Wrappers.<SchoolCalendar>lambdaQuery()
                    .eq(SchoolCalendar::getDate, item.date()));
            if (existing == null) {
                SchoolCalendar calendar = new SchoolCalendar();
                calendar.setDate(item.date());
                calendar.setDayType(item.dayType());
                calendar.setName(item.name());
                calendar.setRemark(item.remark());
                calendar.setCreatedBy(operatorId);
                mapper.insert(calendar);
            } else {
                existing.setDayType(item.dayType());
                existing.setName(item.name());
                existing.setRemark(item.remark());
                mapper.updateById(existing);
            }
        }
        return items.size();
    }

    public void delete(Long id) {
        SchoolCalendar calendar = mapper.selectById(id);
        if (calendar == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "校历记录不存在");
        }
        mapper.deleteById(id);
    }
}

package edu.hebeu.campus.module.calendar.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import edu.hebeu.campus.module.calendar.entity.CalendarEvent;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CalendarEventMapper extends BaseMapper<CalendarEvent> {
}

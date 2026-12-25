package edu.hebeu.campus.module.message.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import edu.hebeu.campus.module.message.entity.Conversation;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ConversationMapper extends BaseMapper<Conversation> {
}

package edu.hebeu.campus.support;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;

import java.util.HashSet;
import java.util.Set;

/**
 * 纯单元测试（无 Spring 上下文）中初始化 MyBatis-Plus 实体列缓存，
 * 使 LambdaQueryWrapper.select(...) 等会立即解析列的调用可以运行。
 */
public final class TableInfoTestSupport {

    private static final Set<Class<?>> INITIALIZED = new HashSet<>();

    private TableInfoTestSupport() {
    }

    public static synchronized void init(Class<?>... entities) {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        for (Class<?> entity : entities) {
            if (INITIALIZED.add(entity)) {
                TableInfoHelper.initTableInfo(assistant, entity);
            }
        }
    }
}

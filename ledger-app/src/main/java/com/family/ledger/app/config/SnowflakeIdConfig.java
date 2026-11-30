package com.family.ledger.app.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.BeanPropertyWriter;
import com.fasterxml.jackson.databind.ser.BeanSerializerModifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.util.List;

/**
 * 雪花 ID 是 19 位 Long，JS Number 安全整数只有 16 位，
 * 浏览器 JSON.parse 会精度丢失（如 ...3730 变成 ...3700），
 * 导致前端下拉框 value 就是错的，保存时报「账户不存在」。
 *
 * 这里把所有 id / xxxId 字段序列化为字符串，金额等其它 Long 字段保持数字，
 * 网页版与 uni-app 两端同时受益。
 */
@Configuration
public class SnowflakeIdConfig {

    @Bean
    public SimpleModule snowflakeIdModule() {
        SimpleModule module = new SimpleModule();
        module.setSerializerModifier(new BeanSerializerModifier() {
            @Override
            public List<BeanPropertyWriter> changeProperties(SerializationConfig config,
                    BeanDescription beanDesc, List<BeanPropertyWriter> beanProperties) {
                for (BeanPropertyWriter writer : beanProperties) {
                    String name = writer.getName();
                    if ("id".equals(name) || name.endsWith("Id")) {
                        writer.assignSerializer(new JsonSerializer<Object>() {
                            @Override
                            public void serialize(Object value, JsonGenerator gen, SerializerProvider serializers)
                                    throws IOException {
                                if (value == null) gen.writeNull();
                                else gen.writeString(value.toString());
                            }
                        });
                    }
                }
                return beanProperties;
            }
        });
        return module;
    }
}

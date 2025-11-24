package com.bupt.ticket.common.utils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.type.TypeFactory;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * JSON序列化工具类 - 基于Jackson
 */
public class JsonUtils {
    private static final ObjectMapper objectMapper = new ObjectMapper();
    // 添加类型工厂实例
    private static final TypeFactory typeFactory = objectMapper.getTypeFactory();

    static {
        // 支持Java 8时间API
        objectMapper.registerModule(new JavaTimeModule());
    }

    private JsonUtils() {
        // 工具类，防止实例化
    }

    /**
     * 对象转JSON字符串
     */
    public static String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("JSON序列化失败", e);
        }
    }

    /**
     * 获取类型工厂（用于构造复杂泛型类型）
     */
    public static TypeFactory getTypeFactory() {
        return typeFactory;
    }

    /**
     * JSON字符串转对象
     */
    public static <T> T fromJson(String json, Class<T> clazz) {
        try {
            return objectMapper.readValue(json, clazz);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("JSON反序列化失败", e);
        }
    }

    /**
     * 从JSON字符串转换复杂类型（如List<T>, Map<K,V>等）
     */
    public static <T> T fromJson(String json, JavaType javaType) {
        try {
            return objectMapper.readValue(json, javaType);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("JSON反序列化失败", e);
        }
    }

    /**
     * 转换对象到复杂类型（用于Object到泛型集合的转换）
     */
    public static <T> T convertValue(Object fromValue, JavaType javaType) {
        return objectMapper.convertValue(fromValue, javaType);
    }

    /**
     * 使用TypeReference处理复杂类型（替代方法）
     */
    public static <T> T fromJson(String json, TypeReference<T> typeReference) {
        try {
            return objectMapper.readValue(json, typeReference);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("JSON反序列化失败", e);
        }
    }


    /**
     * 对象转美化JSON字符串（用于调试）
     */
    public static String toPrettyJson(Object obj) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("JSON美化序列化失败", e);
        }
    }

    /**
     * 安全地从JSON转换，失败返回null
     */
    public static <T> T safeFromJson(String json, Class<T> clazz) {
        try {
            return fromJson(json, clazz);
        } catch (Exception e) {
            return null;
        }
    }
}
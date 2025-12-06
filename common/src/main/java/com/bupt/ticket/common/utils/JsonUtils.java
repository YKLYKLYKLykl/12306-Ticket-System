package com.bupt.ticket.common.utils;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.ArrayList;
import java.util.List;

/**
 * JSON 工具类 - 最终完整版
 * 1. 包含 TypeReference 支持
 * 2. 包含 toPrettyJson 支持
 * 3. 默认禁用缩进（防止 Socket 传输问题）
 */
public class JsonUtils {
    private static final ObjectMapper objectMapper = new ObjectMapper();

    static {
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        // 【关键】默认禁止缩进，保证 Socket 传输是一行
        objectMapper.disable(SerializationFeature.INDENT_OUTPUT);
    }

    /**
     * 对象转JSON字符串
     */
    public static String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            e.printStackTrace();
            return "{}";
        }
    }

    /**
     * 【修复】对象转美化JSON字符串（用于调试打印）
     * 即使全局禁用了缩进，这里使用 writerWithDefaultPrettyPrinter 强制缩进
     */
    public static String toPrettyJson(Object obj) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(obj);
        } catch (Exception e) {
            return toJson(obj); // 降级为普通JSON
        }
    }

    /**
     * JSON转对象 (Class)
     */
    public static <T> T fromJson(String json, Class<T> clazz) {
        try {
            if (json == null || json.trim().isEmpty()) return null;
            return objectMapper.readValue(json, clazz);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * JSON转复杂对象 (TypeReference)
     */
    public static <T> T fromJson(String json, TypeReference<T> typeReference) {
        try {
            if (json == null || json.trim().isEmpty()) return null;
            return objectMapper.readValue(json, typeReference);
        } catch (Exception e) {
            System.err.println("JSON反序列化失败 (TypeReference): " + e.getMessage());
            return null;
        }
    }

    /**
     * 安全转换 (Class)
     */
    public static <T> T safeFromJson(String json, Class<T> clazz) {
        return fromJson(json, clazz);
    }

    /**
     * 安全转换 (TypeReference)
     */
    public static <T> T safeFromJson(String json, TypeReference<T> typeReference) {
        return fromJson(json, typeReference);
    }

    /**
     * 解析JSON数组
     */
    public static <T> List<T> safeFromJsonArray(String json, Class<T> elementClass) {
        try {
            if (json == null || json.trim().isEmpty()) return new ArrayList<>();
            return objectMapper.readValue(json, objectMapper.getTypeFactory().constructCollectionType(List.class, elementClass));
        } catch (Exception e) {
            System.err.println("JSON数组解析失败: " + e.getMessage());
            return new ArrayList<>();
        }
    }
}
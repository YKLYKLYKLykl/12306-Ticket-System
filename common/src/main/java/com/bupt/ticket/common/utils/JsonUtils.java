package com.bupt.ticket.common.utils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.type.TypeFactory;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.util.List;
import java.util.ArrayList;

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
        // 忽略未知属性
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        // 允许空值
        objectMapper.configure(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT, true);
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
            if (json == null || json.trim().isEmpty()) {
                throw new RuntimeException("JSON字符串为空");
            }
            return objectMapper.readValue(json, clazz);
        } catch (JsonProcessingException e) {
            // 添加详细错误信息
            String errorMsg = String.format("JSON反序列化失败: %s, JSON: %s", e.getMessage(),
                    json.length() > 200 ? json.substring(0, 200) + "..." : json);
            throw new RuntimeException(errorMsg, e);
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
            if (json == null || json.trim().isEmpty()) {
                System.err.println("JSON字符串为空");
                return null;
            }
            T result = objectMapper.readValue(json, clazz);
            System.out.println("✅ JSON反序列化成功: " + clazz.getSimpleName());
            return result;
        } catch (Exception e) {
            System.err.println("❌ JSON反序列化失败: " + e.getMessage());
            System.err.println("📄 原始JSON: " + (json.length() > 200 ? json.substring(0, 200) + "..." : json));
            return null;
        }
    }

    /**
     * 解析JSON数组为List
     */
    public static <T> List<T> fromJsonArray(String json, Class<T> elementClass) {
        try {
            return objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, elementClass));
        } catch (Exception e) {
            throw new RuntimeException("JSON数组反序列化失败: " + e.getMessage(), e);
        }
    }

    /**
     * 安全解析JSON数组 - 失败返回空列表
     */
    public static <T> List<T> safeFromJsonArray(String json, Class<T> elementClass) {
        try {
            return objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, elementClass));
        } catch (Exception e) {
            System.err.println("JSON数组反序列化失败: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /**
     * 安全使用TypeReference进行复杂类型转换 - 失败返回null
     */
    public static <T> T safeFromJson(String json, TypeReference<T> typeReference) {
        try {
            return objectMapper.readValue(json, typeReference);
        } catch (Exception e) {
            System.err.println("JSON反序列化失败: " + e.getMessage());
            return null;
        }
    }
}
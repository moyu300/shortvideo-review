package com.high.kafka;

import lombok.Data;

/**
 * 缓存失效广播消息。
 * keyType 用于把字符串 key 还原为正确的类型（L1 的 key 可能是 Long 或 String）。
 */
@Data
public class CacheInvalidationMessage {

    private String cache;
    private String keyType;   // long / string
    private String key;
    private boolean allEntries;
    private String source;    // 发送实例 ID，用于跳过自己的消息
}

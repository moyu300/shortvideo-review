package com.high.video.dto;

/**
 * 预签名播放地址，expiresAt 为毫秒时间戳。
 */
public record PlaybackResponse(String url, long expiresAt) {
}

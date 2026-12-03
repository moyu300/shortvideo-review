package com.high.review.machine;

/**
 * 机器审核命中的风险片段，时间单位为秒。
 */
public record MachineFinding(String label, int startSec, int endSec, int confidence) {
}

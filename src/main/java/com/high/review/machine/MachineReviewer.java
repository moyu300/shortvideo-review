package com.high.review.machine;

import com.high.video.entity.Video;

/**
 * 机器审核策略。默认使用规则模拟，后续可替换为真实 AI / 云审核实现。
 */
public interface MachineReviewer {

    MachineReviewResult review(Video video);
}

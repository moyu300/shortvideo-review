package com.high;

import com.high.review.entity.ReviewResult;
import com.high.review.machine.MachineReviewResult;
import com.high.review.machine.SimulatedMachineReviewer;
import com.high.video.entity.Video;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimulatedMachineReviewerTest {

    private final SimulatedMachineReviewer reviewer = new SimulatedMachineReviewer();

    @Test
    @DisplayName("标题命中违规关键词：驳回并生成命中片段")
    void violationTitleProducesFindings() {
        MachineReviewResult result = reviewer.review(video(7L, "违规视频", 60));

        assertEquals(ReviewResult.REJECT, result.result());
        assertTrue(result.reason().contains("违规"));
        assertFalse(result.findings().isEmpty());
        assertEquals("涉黄低俗", result.findings().get(0).label());
        assertTrue(result.findings().get(0).endSec() > result.findings().get(0).startSec());
        assertTrue(result.findings().get(0).confidence() > 0);
    }

    @Test
    @DisplayName("标题命中广告关键词：映射广告风险标签")
    void adTitleMatchesAdTag() {
        MachineReviewResult result = reviewer.review(video(8L, "这是一条广告", 60));

        assertEquals(ReviewResult.REJECT, result.result());
        assertEquals("违规广告", result.findings().get(0).label());
    }

    @Test
    @DisplayName("正常标题：通过且无命中片段")
    void normalTitlePasses() {
        MachineReviewResult result = reviewer.review(video(9L, "周末去公园散步", 60));

        assertEquals(ReviewResult.PASS, result.result());
        assertTrue(result.findings().isEmpty());
    }

    private Video video(Long id, String title, Integer durationSec) {
        Video video = new Video();
        video.setId(id);
        video.setTitle(title);
        video.setDurationSec(durationSec);
        return video;
    }
}

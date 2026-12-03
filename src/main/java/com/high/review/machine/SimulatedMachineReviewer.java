package com.high.review.machine;

import com.high.review.entity.ReviewResult;
import com.high.video.entity.Video;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 规则模拟机器审核：根据标题关键词生成结论和违规片段，不依赖外部 AI 服务。
 */
@Component
public class SimulatedMachineReviewer implements MachineReviewer {

    private record Rule(String keyword, String label, String reason) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("广告", "违规广告", "标题命中广告导流规则"),
            new Rule("赌博", "赌博", "标题命中赌博规则"),
            new Rule("血腥", "暴力血腥", "标题命中血腥暴力规则"),
            new Rule("违规", "涉黄低俗", "标题命中违规关键词"),
            new Rule("reject", "涉黄低俗", "标题命中 reject 关键词")
    );

    @Override
    public MachineReviewResult review(Video video) {
        Rule matched = match(video.getTitle());
        if (matched == null) {
            return new MachineReviewResult(ReviewResult.PASS, "规则扫描完成，未命中风险项", List.of());
        }

        int duration = video.getDurationSec() == null ? 60 : Math.max(video.getDurationSec(), 5);
        long seed = video.getId() == null ? 1 : video.getId();
        int start = Math.max(2, 6 + (int) (seed % 9));
        if (start >= duration - 2) {
            start = Math.max(1, duration / 3);
        }
        int end = Math.min(duration, start + 5);
        int confidence = 80 + (int) (seed % 16);

        List<MachineFinding> findings = new ArrayList<>();
        findings.add(new MachineFinding(matched.label(), start, end, confidence));
        if (duration - end > 3) {
            int secondStart = Math.min(duration - 2, start + 22);
            findings.add(new MachineFinding(matched.label(), secondStart,
                    Math.min(duration, secondStart + 5), Math.max(70, confidence - 8)));
        }
        return new MachineReviewResult(ReviewResult.REJECT, "规则命中：" + matched.reason(), findings);
    }

    private Rule match(String title) {
        if (title == null || title.isBlank()) {
            return null;
        }
        String lower = title.toLowerCase(Locale.ROOT);
        for (Rule rule : RULES) {
            if (lower.contains(rule.keyword().toLowerCase(Locale.ROOT))) {
                return rule;
            }
        }
        return null;
    }
}

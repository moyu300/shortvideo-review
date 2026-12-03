package com.high.review.machine;

import java.util.List;

public record MachineReviewResult(String result, String reason, List<MachineFinding> findings) {
}

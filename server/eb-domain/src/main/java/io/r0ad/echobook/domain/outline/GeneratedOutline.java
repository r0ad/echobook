package io.r0ad.echobook.domain.outline;

import java.util.List;

public record GeneratedOutline(List<StoryThemeAssignment> assignments) {
  public GeneratedOutline {
    assignments = List.copyOf(assignments == null ? List.of() : assignments);
  }
}

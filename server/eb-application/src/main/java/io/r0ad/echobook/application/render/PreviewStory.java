package io.r0ad.echobook.application.render;

/** 预览中的一篇：标题、正文与照片数（照片本轮只参与排版留白）。 */
public record PreviewStory(String title, String body, int photoCount) {

  public PreviewStory {
    if (title == null || title.isBlank()) {
      throw new IllegalArgumentException("title required");
    }
    if (body == null || body.isBlank()) {
      throw new IllegalArgumentException("body required");
    }
    if (photoCount < 0) {
      throw new IllegalArgumentException("photoCount must be >= 0");
    }
  }
}

package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.domain.asset.Asset;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.story.Story;

public final class Views {

  private Views() {
  }

  public record BookView(
      String id,
      String title,
      String subtitle,
      String dedication,
      String status,
      String createdAt,
      String updatedAt) {
    public static BookView of(Book book) {
      return new BookView(
          book.id(),
          book.title(),
          book.subtitle(),
          book.dedication(),
          book.status().name().toLowerCase(),
          book.createdAt().toString(),
          book.updatedAt().toString());
    }
  }

  public record StoryView(
      String id,
      String bookId,
      String content,
      String status,
      int wordCount,
      String createdAt) {
    public static StoryView of(Story story) {
      return new StoryView(
          story.id(),
          story.bookId(),
          story.content(),
          story.status().name().toLowerCase(),
          story.wordCount(),
          story.createdAt().toString());
    }
  }

  public record AssetView(
      String id,
      String bookId,
      String filename,
      String mime,
      long size,
      Integer width,
      Integer height,
      String url) {
    public static AssetView of(Asset asset) {
      return new AssetView(
          asset.id(),
          asset.bookId(),
          asset.filename(),
          asset.mime(),
          asset.sizeBytes(),
          asset.width(),
          asset.height(),
          "/api/v1/assets/" + asset.id());
    }
  }
}

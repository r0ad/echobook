package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.conversation.ConversationDetail;
import io.r0ad.echobook.domain.asset.Asset;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.conversation.Conversation;
import io.r0ad.echobook.domain.conversation.Message;
import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftFact;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.draft.FinalStatus;
import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.story.Story;
import java.time.Instant;
import java.util.List;

public final class Views {

  private Views() {
  }

  public record BookView(
      String id,
      String title,
      String subtitle,
      String dedication,
      String ownerId,
      String status,
      String role,
      String createdAt,
      String updatedAt) {
    public static BookView of(Book book, MemberRole role) {
      return new BookView(
          book.id(),
          book.title(),
          book.subtitle(),
          book.dedication(),
          book.ownerId(),
          book.status().name().toLowerCase(),
          role.name().toLowerCase(),
          book.createdAt().toString(),
          book.updatedAt().toString());
    }
  }

  public record TrashedBookView(
      String id,
      String title,
      String subtitle,
      String dedication,
      String status,
      String role,
      String createdAt,
      String updatedAt,
      String trashedAt,
      String purgeAt) {
    public static TrashedBookView of(io.r0ad.echobook.domain.book.TrashedBook trashed) {
      Book book = trashed.book();
      return new TrashedBookView(
          book.id(),
          book.title(),
          book.subtitle(),
          book.dedication(),
          book.status().name().toLowerCase(),
          MemberRole.OWNER.name().toLowerCase(),
          book.createdAt().toString(),
          book.updatedAt().toString(),
          trashed.trashedAt().toString(),
          trashed.trashedAt()
              .plus(io.r0ad.echobook.application.book.BookLifecycleService.RETENTION)
              .toString());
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

  public record ConversationView(
      String id,
      String bookId,
      String storytellerId,
      String state,
      String lastTurnId,
      String summary,
      String createdAt,
      String updatedAt) {
    public static ConversationView of(Conversation conversation) {
      return new ConversationView(
          conversation.id(),
          conversation.bookId(),
          conversation.storytellerId(),
          conversation.state().name().toLowerCase(),
          conversation.lastTurnId(),
          conversation.summary(),
          conversation.createdAt().toString(),
          conversation.updatedAt().toString());
    }
  }

  public record MessageView(
      String id,
      String conversationId,
      String turnId,
      String role,
      String content,
      String createdAt) {
    public static MessageView of(Message message) {
      return new MessageView(
          message.id(),
          message.conversationId(),
          message.turnId(),
          message.role().name().toLowerCase(),
          message.content(),
          message.createdAt().toString());
    }
  }

  public record ConversationTurnView(
      ConversationView conversation, MessageView userMessage, MessageView reply) {
    public static ConversationTurnView of(
        Conversation conversation, Message userMessage, Message reply) {
      return new ConversationTurnView(
          ConversationView.of(conversation), MessageView.of(userMessage), MessageView.of(reply));
    }

    public static ConversationTurnView of(
        io.r0ad.echobook.application.conversation.ConversationTurn turn) {
      return of(turn.conversation(), turn.userMessage(), turn.reply());
    }
  }

  public record ConversationDetailView(ConversationView conversation, List<MessageView> messages) {
    public static ConversationDetailView of(ConversationDetail detail) {
      return new ConversationDetailView(
          ConversationView.of(detail.conversation()),
          detail.messages().stream().map(MessageView::of).toList());
    }
  }

  public record MemoryView(
      String id,
      String bookId,
      String storyId,
      String type,
      String value,
      String quote,
      String status,
      String createdAt,
      String updatedAt) {
    public static MemoryView of(Memory memory) {
      return new MemoryView(
          memory.id(),
          memory.bookId(),
          memory.storyId(),
          memory.type().name().toLowerCase(),
          memory.value(),
          memory.quote(),
          memory.status().name().toLowerCase(),
          memory.createdAt().toString(),
          memory.updatedAt().toString());
    }
  }

  public record DraftParagraphView(
      int orderNo,
      String text,
      String sourceQuote,
      boolean needsConfirmation,
      String verificationStatus,
      List<DraftFactView> facts) {

    public static DraftParagraphView of(DraftParagraph paragraph) {
      return new DraftParagraphView(
          paragraph.orderNo(),
          paragraph.text(),
          paragraph.sourceQuote(),
          paragraph.needsConfirmation(),
          paragraph.verificationStatus().name(),
          paragraph.facts().stream().map(DraftFactView::of).toList());
    }
  }

  public record DraftFactView(
      String id,
      String paragraphId,
      int orderNo,
      String type,
      String value,
      String status,
      String evidence,
      String resolution,
      String resolvedBy,
      Instant resolvedAt) {

    public static DraftFactView of(DraftFact fact) {
      return new DraftFactView(
          fact.id(),
          fact.paragraphId(),
          fact.orderNo(),
          fact.type().name(),
          fact.value(),
          fact.status().name(),
          fact.evidence(),
          fact.resolution().name(),
          fact.resolvedBy(),
          fact.resolvedAt());
    }
  }

  public record DraftView(
      String id,
      String storyId,
      int version,
      String title,
      String status,
      String generatedBy,
      Instant createdAt,
      List<DraftParagraphView> paragraphs,
      int pendingFacts,
      int checkedFacts) {

    public static DraftView of(DraftWithParagraphs value) {
      return new DraftView(
          value.draft().id(),
          value.draft().storyId(),
          value.draft().version(),
          value.draft().title(),
          value.draft().status().name(),
          value.draft().generatedBy(),
          value.draft().createdAt(),
          value.paragraphs().stream().map(DraftParagraphView::of).toList(),
          value.pendingFacts(),
          value.checkedFacts());
    }
  }

  public record DraftFactsView(
      String draftId,
      int version,
      int pendingFacts,
      int checkedFacts,
      List<DraftFactView> facts) {

    public static DraftFactsView of(DraftWithParagraphs value) {
      return new DraftFactsView(
          value.draft().id(),
          value.draft().version(),
          value.pendingFacts(),
          value.checkedFacts(),
          value.paragraphs().stream()
              .flatMap(paragraph -> paragraph.facts().stream())
              .map(DraftFactView::of)
              .toList());
    }
  }

  public record DraftVersionView(String id, int version, String title, Instant createdAt) {

    public static DraftVersionView of(Draft draft) {
      return new DraftVersionView(
          draft.id(), draft.version(), draft.title(), draft.createdAt());
    }
  }

  public record FinalStatusView(
      String storyId,
      boolean confirmed,
      String source,
      String draftId,
      Integer draftVersion,
      int revision,
      String confirmedBy,
      Instant confirmedAt) {

    public static FinalStatusView of(FinalStatus status) {
      return new FinalStatusView(
          status.storyId(),
          status.confirmed(),
          status.source() == null ? null : status.source().name(),
          status.draftId(),
          status.draftVersion(),
          status.revision(),
          status.confirmedBy(),
          status.confirmedAt());
    }
  }

  public record OutlineStoryView(String id) {
    public static OutlineStoryView of(io.r0ad.echobook.domain.outline.OutlineNode node) {
      return new OutlineStoryView(node.storyId());
    }
  }

  public record OutlineChapterView(
      String theme, String title, int count, List<OutlineStoryView> stories) {
  }

  public record OutlineView(
      String bookId,
      int version,
      Instant createdAt,
      int totalStories,
      List<OutlineChapterView> chapters,
      List<String> gaps) {

    public static OutlineView of(io.r0ad.echobook.domain.outline.Outline outline) {
      List<OutlineChapterView> chapters = outline.chapters().stream()
          .map(chapter -> new OutlineChapterView(
              chapter.theme().name().toLowerCase(java.util.Locale.ROOT),
              chapter.title(),
              outline.storiesOf(chapter.id()).size(),
              outline.storiesOf(chapter.id()).stream().map(OutlineStoryView::of).toList()))
          .toList();
      return new OutlineView(
          outline.bookId(),
          outline.version(),
          outline.createdAt(),
          outline.storyIds().size(),
          chapters,
          outline.gaps().stream()
              .map(theme -> theme.name().toLowerCase(java.util.Locale.ROOT))
              .toList());
    }
  }
}

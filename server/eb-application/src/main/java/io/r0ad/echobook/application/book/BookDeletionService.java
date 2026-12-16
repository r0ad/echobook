package io.r0ad.echobook.application.book;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.asset.AssetRepository;
import io.r0ad.echobook.domain.asset.AssetStorage;
import io.r0ad.echobook.domain.book.BookRepository;

/** 所有者永久删除一本书：数据库记录与本地照片文件一并清除。 */
public class BookDeletionService {
  private final BookRepository books;
  private final AssetRepository assets;
  private final AssetStorage storage;

  public BookDeletionService(BookRepository books, AssetRepository assets, AssetStorage storage) {
    this.books = books;
    this.assets = assets;
    this.storage = storage;
  }

  public void purge(String bookId, String userId) {
    var book = books.findById(bookId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    if (!book.ownerId().equals(userId)) {
      // 已移入回收站的书对普通成员不可见；仍在书架上的协作者明确提示无权限。
      if (books.isMember(bookId, userId)) {
        throw new BusinessException(ErrorCode.FORBIDDEN, "只有所有者可以删除本书");
      }
      throw new BusinessException(ErrorCode.NOT_FOUND, "书不存在");
    }
    var keys = assets.findByBookId(bookId).stream().map(a -> a.storageKey()).toList();
    books.deleteCascade(bookId);
    for (String key : keys) {
      try {
        storage.delete(key);
      } catch (RuntimeException ignored) {
        // 记录已删除；孤立文件可由运维清理，不影响删除结果。
      }
    }
  }
}

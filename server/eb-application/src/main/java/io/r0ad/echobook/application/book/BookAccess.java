package io.r0ad.echobook.application.book;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.book.MemberRole;

/** 不依赖具体服务实例的书级写权限检查。 */
public final class BookAccess {
  private BookAccess() {}

  public static void requireWriter(BookRepository books, String bookId, String userId) {
    MemberRole role = books.roleOf(bookId, userId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    if (role == MemberRole.READER) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "读者不能修改本书内容");
    }
  }
}

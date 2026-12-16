package io.r0ad.echobook.domain.user;

import java.util.List;

/** 永久清理一个账号及其个人内容，返回需要同步删除的文件键。 */
public interface AccountDataPurger {

  /**
   * 在同一事务内删除账号、其拥有的书籍及全部附属数据、其在其他书籍中的数据。
   *
   * @return 被删除照片的存储键；调用方在事务提交后清理文件
   */
  List<String> purge(String userId);
}

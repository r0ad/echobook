package io.r0ad.echobook.domain.share;

import java.util.List;

/** 公开阅读页所需的只读快照，不包含作者、邮箱或其他成员信息。 */
public record SharedDraft(String bookTitle, String draftTitle, List<String> paragraphs) {}

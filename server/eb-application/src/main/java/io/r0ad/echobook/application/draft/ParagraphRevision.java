package io.r0ad.echobook.application.draft;

/** 人工修订提交的一段正文与原文出处。 */
public record ParagraphRevision(String text, String sourceQuote) {}

package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.asset.AssetService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.asset.Asset;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class AssetController {

  private final AssetService assets;
  private final CurrentUserResolver currentUser;

  public AssetController(AssetService assets, CurrentUserResolver currentUser) {
    this.assets = assets;
    this.currentUser = currentUser;
  }

  @PostMapping("/api/v1/books/{bookId}/assets")
  public ResponseEntity<ApiResponse<Views.AssetView>> upload(
      @PathVariable String bookId,
      @RequestParam("file") MultipartFile file,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      HttpServletRequest request) {
    User user = currentUser.resolve(request);
    try {
      Asset asset =
          assets.upload(
              bookId, user.id(), file.getOriginalFilename(), file.getContentType(),
              file.getBytes(), idempotencyKey);
      return ResponseEntity.status(HttpStatus.CREATED)
          .body(ApiResponse.ok(Views.AssetView.of(asset)));
    } catch (IOException e) {
      throw new BusinessException(ErrorCode.INTERNAL_ERROR, "读取上传文件失败");
    }
  }

  @GetMapping("/api/v1/assets/{assetId}")
  public ResponseEntity<byte[]> download(
      @PathVariable String assetId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    Asset asset = assets.getForMember(assetId, user.id());
    byte[] content = assets.content(assetId, user.id());
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(asset.mime()))
        .cacheControl(CacheControl.noCache())
        .header("Content-Disposition", "inline; filename=\"" + asset.id() + "\"")
        .body(content);
  }

  @GetMapping("/api/v1/books/{bookId}/assets")
  public ApiResponse<List<Views.AssetView>> list(
      @PathVariable String bookId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    return ApiResponse.ok(
        assets.listForMember(bookId, user.id()).stream().map(Views.AssetView::of).toList());
  }
}

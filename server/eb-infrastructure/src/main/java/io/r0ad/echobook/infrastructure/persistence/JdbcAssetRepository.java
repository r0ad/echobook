package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.asset.Asset;
import io.r0ad.echobook.domain.asset.AssetRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAssetRepository implements AssetRepository {

  private final JdbcClient jdbc;

  public JdbcAssetRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void save(Asset asset) {
    jdbc.sql("""
            INSERT INTO eb_asset (id, book_id, uploader_id, filename, mime, size_bytes, sha256,
                                  width, height, storage_key, created_at)
            VALUES (:id, :bookId, :uploaderId, :filename, :mime, :sizeBytes, :sha256,
                    :width, :height, :storageKey, :createdAt)
            """)
        .param("id", asset.id())
        .param("bookId", asset.bookId())
        .param("uploaderId", asset.uploaderId())
        .param("filename", asset.filename())
        .param("mime", asset.mime())
        .param("sizeBytes", asset.sizeBytes())
        .param("sha256", asset.sha256())
        .param("width", asset.width())
        .param("height", asset.height())
        .param("storageKey", asset.storageKey())
        .param("createdAt", Timestamp.from(asset.createdAt()))
        .update();
  }

  @Override
  public Optional<Asset> findById(String assetId) {
    return jdbc.sql("SELECT * FROM eb_asset WHERE id = :id")
        .param("id", assetId)
        .query((rs, rowNum) -> map(rs))
        .optional();
  }

  @Override
  public List<Asset> findByBookId(String bookId) {
    return jdbc.sql(
            "SELECT * FROM eb_asset WHERE book_id = :bookId ORDER BY created_at DESC, id DESC")
        .param("bookId", bookId)
        .query((rs, rowNum) -> map(rs))
        .list();
  }

  private static Asset map(ResultSet rs) throws SQLException {
    int rawWidth = rs.getInt("width");
    Integer width = rs.wasNull() ? null : rawWidth;
    int rawHeight = rs.getInt("height");
    Integer height = rs.wasNull() ? null : rawHeight;
    return new Asset(
        rs.getString("id"),
        rs.getString("book_id"),
        rs.getString("uploader_id"),
        rs.getString("filename"),
        rs.getString("mime"),
        rs.getLong("size_bytes"),
        rs.getString("sha256"),
        width,
        height,
        rs.getString("storage_key"),
        rs.getTimestamp("created_at").toInstant());
  }
}

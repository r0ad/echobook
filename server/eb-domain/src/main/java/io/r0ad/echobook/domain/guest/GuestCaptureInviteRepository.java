package io.r0ad.echobook.domain.guest;

import java.util.Optional;

public interface GuestCaptureInviteRepository {

  void save(GuestCaptureInvite invite);

  Optional<GuestCaptureInvite> findByTokenHash(String tokenHash);
}

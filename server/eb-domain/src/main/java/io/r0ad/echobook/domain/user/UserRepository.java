package io.r0ad.echobook.domain.user;

import java.util.Optional;

public interface UserRepository {

  Optional<User> findById(String userId);

  Optional<User> findByEmail(String email);

  void save(User user);
}

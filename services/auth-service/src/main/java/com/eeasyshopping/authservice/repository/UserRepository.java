package com.eeasyshopping.authservice.repository;

import com.eeasyshopping.authservice.domain.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, String> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    Optional<User> findByIdAndDeletedAtIsNull(String id);

    Optional<User> findByEmailIgnoreCaseAndDeletedAtIsNull(String email);

    Optional<User> findByVerificationTokenAndDeletedAtIsNull(String verificationToken);

    Optional<User> findByPasswordResetTokenAndDeletedAtIsNull(String passwordResetToken);

    Optional<User> findByGoogleSubAndDeletedAtIsNull(String googleSub);
}

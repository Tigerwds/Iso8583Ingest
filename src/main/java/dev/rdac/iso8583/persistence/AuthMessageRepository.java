package dev.rdac.iso8583.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Data access for {@link AuthMessage}.
 *
 * <p>Spring Data JPA generates the implementation at startup, so save, findById, findAll,
 * count and delete come for free. Add derived query methods (for example
 * {@code List<AuthMessage> findByMti(String mti)}) only when something needs them.
 */
public interface AuthMessageRepository extends JpaRepository<AuthMessage, Long> {
}

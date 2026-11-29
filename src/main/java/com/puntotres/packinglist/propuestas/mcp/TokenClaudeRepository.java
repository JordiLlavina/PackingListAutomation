package com.puntotres.packinglist.propuestas.mcp;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TokenClaudeRepository extends JpaRepository<TokenClaude, Long> {

    Optional<TokenClaude> findByTokenHash(String tokenHash);

    List<TokenClaude> findAllByOrderByIdDesc();
}

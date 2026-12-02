package com.example.nss.user.service;

import com.example.nss.user.entity.User;
import com.example.nss.user.exception.StepUpRequiredException;
import com.example.nss.user.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StepUpProofService {
  private final JwtService jwtService;
  private final RefreshSessionService refreshSessions;
  private final UserService users;

  public void requireValid(String proof, String actorEmail) {
    requireValid(proof, users.entityByEmail(actorEmail));
  }

  public void requireValid(String proof, User actor) {
    if (!jwtService.isStepUpProofValid(
        proof, actor, refreshSessions.currentGeneration(actor.getId()))) {
      throw new StepUpRequiredException();
    }
  }
}

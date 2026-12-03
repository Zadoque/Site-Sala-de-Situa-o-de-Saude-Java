package com.example.nss.user.security;

import com.example.nss.shared.security.EmailNormalizer;
import com.example.nss.shared.security.authentication.AuthenticatedPrincipal;
import com.example.nss.shared.security.authentication.AuthenticatedUserProvider;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.UserRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService, AuthenticatedUserProvider {

  private final UserRepository userRepository;

  @Override
  public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {

    User user =
        userRepository
            .findByEmailIgnoreCase(EmailNormalizer.normalize(email))
            .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado"));

    return toUserDetails(user);
  }

  @Override
  public AuthenticatedPrincipal loadById(long id) throws UsernameNotFoundException {
    return (AuthenticatedPrincipal) loadUserById(id);
  }

  public UserDetails loadUserById(Long id) throws UsernameNotFoundException {
    return toUserDetails(
        userRepository
            .findById(id)
            .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado")));
  }

  private UserDetails toUserDetails(User user) {
    if (user.getPassword() == null)
      throw new UsernameNotFoundException("Conta ainda não configurada");
    List<String> roles =
        user.getId() == null ? List.of() : userRepository.findActiveRoleCodes(user.getId());
    List<String> grants =
        user.getId() == null ? List.of() : userRepository.findActiveGrantCodes(user.getId());
    return new VersionedUserDetails(
        user, roles == null ? List.of() : roles, grants == null ? List.of() : grants);
  }
}

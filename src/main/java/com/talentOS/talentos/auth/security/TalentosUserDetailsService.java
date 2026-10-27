package com.talentOS.talentos.auth.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.talentOS.talentos.user.UserCredentialRules;
import com.talentOS.talentos.user.repository.UserRepository;

/** Spring Security calls this during login to find the account for the submitted email. */
@Service
public class TalentosUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public TalentosUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        return userRepository.findByEmailWithOrganization(UserCredentialRules.normalizeEmail(email))
                .map(TalentosUserDetails::from)
                // The provider turns this into BadCredentialsException, so "unknown email" and
                // "wrong password" are indistinguishable to the client.
                .orElseThrow(() -> new UsernameNotFoundException("No user for the given email"));
    }
}

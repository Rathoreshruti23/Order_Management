package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.request.ConfirmEmailRequest;
import com.shrunity.Itfirm.DTO.request.ForgotPasswordRequest;
import com.shrunity.Itfirm.DTO.request.LoginRequest;
import com.shrunity.Itfirm.DTO.request.RegisterRequest;
import com.shrunity.Itfirm.DTO.request.ResetPasswordRequest;
import com.shrunity.Itfirm.DTO.response.AuthResponse;
import com.shrunity.Itfirm.DTO.response.UserResponse;
import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.Service.CustomUserDetailsService;
import com.shrunity.Itfirm.Service.EmailConfirmationService;
import com.shrunity.Itfirm.Service.PasswordResetService;
import com.shrunity.Itfirm.entity.Role;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
    @RequestMapping("/api/auth")
    @RequiredArgsConstructor
    public class AuthController {

        private final UserRepository userRepository;
        private final PasswordEncoder passwordEncoder;
        private final AuthenticationManager authenticationManager;
        private final JwtUtil jwtUtil;
        private final CustomUserDetailsService userDetailsService;
        private final PasswordResetService passwordResetService;
        private final EmailConfirmationService emailConfirmationService;

        @PostMapping("/register")
        public ResponseEntity<?> register(@RequestBody RegisterRequest req) {
            if (userRepository.findByEmail(req.getEmail()).isPresent()) {
                return ResponseEntity.badRequest().body(Map.of("error", "Email already in use"));
            }
            User user = new User();
            user.setFullName(req.getFullName());
            user.setEmail(req.getEmail());
            user.setPassword(passwordEncoder.encode(req.getPassword()));
            user.setRole(Role.ROLE_USER);
            emailConfirmationService.sendLink(userRepository.save(user));
            return ResponseEntity.ok("Registered successfully");
        }

        @PostMapping("/login")
        public ResponseEntity<?> login(@RequestBody LoginRequest req) {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(req.getEmail(), req.getPassword()));

            UserDetails userDetails = userDetailsService.loadUserByUsername(req.getEmail());
            String token = jwtUtil.generateToken(userDetails);

            User user = userRepository.findByEmail(req.getEmail()).orElseThrow();
            return ResponseEntity.ok(new AuthResponse(token, describe(user)));
        }

        // The answer is the same whether or not the account exists
        @PostMapping("/forgot-password")
        public ResponseEntity<?> forgotPassword(@RequestBody ForgotPasswordRequest req) {
            if (!passwordResetService.isAvailable()) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(Map.of("error", "Password reset isn't available right now. Please contact us."));
            }
            if (req.email() != null && !req.email().isBlank()) {
                passwordResetService.sendLink(req.email().trim());
            }
            return ResponseEntity.accepted().build();
        }

        @PostMapping("/reset-password")
        public ResponseEntity<Void> resetPassword(@RequestBody ResetPasswordRequest req) {
            passwordResetService.reset(req.token(), req.password());
            return ResponseEntity.noContent().build();
        }

        @GetMapping("/me")
        public UserResponse me(Authentication authentication) {
            return describe(currentUser(authentication));
        }

        @PostMapping("/confirm-email")
        public ResponseEntity<Void> confirmEmail(@RequestBody ConfirmEmailRequest req) {
            emailConfirmationService.confirm(req.token());
            return ResponseEntity.noContent().build();
        }

        /** For the signed-in customer. */
        @PostMapping("/resend-confirmation")
        public ResponseEntity<Void> resendConfirmation(Authentication authentication) {
            emailConfirmationService.sendLink(currentUser(authentication));
            return ResponseEntity.accepted().build();
        }

        private User currentUser(Authentication authentication) {
            return userRepository.findByEmail(authentication.getName()).orElseThrow();
        }

        private UserResponse describe(User user) {
            return UserResponse.from(user, emailConfirmationService.isNeeded(user));
        }
}

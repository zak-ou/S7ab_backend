package ma.s7hab.backend.auth;

import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.s7hab.backend.user.User;

final class AuthDtos {

    private AuthDtos() {
    }

    record RegistrationRequest(@NotBlank @Size(max = 100) String firstName,
                               @NotBlank @Size(max = 100) String lastName,
                               @NotBlank @Email @Size(max = 254) String email,
                               @NotBlank @Size(min = 12, max = 72) String password,
                               @Size(max = 32) String phoneNumber,
                               User.Gender gender) {

        @AssertTrue(message = "Password must fit within 72 UTF-8 bytes")
        @JsonIgnore
        public boolean isPasswordByteLengthValid() {
            return fitsBcrypt(password);
        }

        @Override
        public String toString() {
            return "RegistrationRequest[redacted]";
        }
    }

    record LoginRequest(@NotBlank @Email @Size(max = 254) String email,
                        @NotBlank @Size(max = 72) String password) {

        @AssertTrue(message = "Password must fit within 72 UTF-8 bytes")
        @JsonIgnore
        public boolean isPasswordByteLengthValid() {
            return fitsBcrypt(password);
        }

        @Override
        public String toString() {
            return "LoginRequest[redacted]";
        }
    }

    record AccessTokenResponse(String accessToken, String tokenType, long expiresIn) {

        @Override
        public String toString() {
            return "AccessTokenResponse[redacted]";
        }
    }

    record CsrfResponse(String headerName, String token) {

        @Override
        public String toString() {
            return "CsrfResponse[redacted]";
        }
    }

    private static boolean fitsBcrypt(String password) {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72
                && password.indexOf('\0') < 0;
    }
}

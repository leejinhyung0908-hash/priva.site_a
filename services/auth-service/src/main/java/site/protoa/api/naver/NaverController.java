package site.protoa.api.naver;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import site.protoa.api.jwt.JwtTokenProvider;
import site.protoa.api.naver.dto.NaverUserInfo;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth/naver")
public class NaverController {

        private final NaverService naverService;
        private final JwtTokenProvider jwtTokenProvider;

        @Value("${frontend.login-callback-url:http://localhost:3000}")
        private String frontendCallbackUrl;

        @Autowired
        public NaverController(NaverService naverService, JwtTokenProvider jwtTokenProvider) {
                this.naverService = naverService;
                this.jwtTokenProvider = jwtTokenProvider;
        }

        /**
         * 네이버 인가 URL 생성 및 반환
         * 프론트엔드에서 이 URL로 리다이렉트
         * 
         * @return 네이버 인가 URL
         */
        @GetMapping("/login")
        public ResponseEntity<Map<String, String>> getNaverAuthUrl() {
                String authUrl = naverService.getAuthorizationUrl();
                Map<String, String> response = new HashMap<>();
                response.put("authUrl", authUrl);
                return ResponseEntity.ok(response);
        }

        /**
         * 네이버 인가 코드 콜백 처리
         * 1. 인가 코드로 액세스 토큰 요청
         * 2. 액세스 토큰으로 사용자 정보 요청
         * 3. JWT 발급 (네이버 ID 기반)
         * 4. 프론트엔드로 리다이렉트
         * 
         * @param code  네이버 인가 코드
         * @param state 상태 값
         * @return 프론트엔드로 리다이렉트 (JWT 토큰 포함)
         */
        @GetMapping("/callback")
        public ResponseEntity<?> naverCallback(@RequestParam("code") String code,
                        @RequestParam("state") String state) {
                try {
                        // 1. 인가 코드로 액세스 토큰 요청
                        var tokenResponse = naverService.getAccessToken(code, state);
                        if (tokenResponse == null || tokenResponse.getAccessToken() == null) {
                                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                                                .body(Map.of("success", false, "message", "네이버 토큰 요청 실패"));
                        }

                        String accessToken = tokenResponse.getAccessToken();

                        // 2. 액세스 토큰으로 사용자 정보 요청
                        NaverUserInfo userInfo = naverService.getUserInfo(accessToken);
                        if (userInfo == null || userInfo.getResponse() == null
                                        || userInfo.getResponse().getId() == null) {
                                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                                                .body(Map.of("success", false, "message", "네이버 사용자 정보 조회 실패"));
                        }

                        // 3. 네이버 ID 추출
                        String naverId = userInfo.getResponse().getId();

                        // 4. JWT 발급 (네이버 ID를 subject로 사용)
                        String jwt = jwtTokenProvider.generateToken(naverId);

                        // 5. 프론트엔드로 리다이렉트 (JWT 토큰 포함)
                        String redirectUrl = frontendCallbackUrl + "?token=" + jwt;

                        return ResponseEntity.status(HttpStatus.FOUND)
                                        .header(HttpHeaders.LOCATION, redirectUrl)
                                        .build();

                } catch (Exception e) {
                        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body(Map.of("success", false, "message",
                                                        "네이버 로그인 처리 중 오류: " + e.getMessage()));
                }
        }
}

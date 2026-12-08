# 마리아주 (Mariajou)

"오늘 자리에는 어떤 술과 안주가 어울릴까?"에서 시작해 "누가 얼마를 보내면 될까?"까지, 술자리의 시작과 끝을 돕는 서비스입니다. 서비스의 핵심은 술자리에서 쌓인 데이터가 다음 추천으로 이어지는 데이터 파이프라인입니다. 함께하는 사람과의 관계, 분위기, 음주 제약, 알레르기를 반영해 술과 안주 조합을 추천하고, 그 안주를 곁들일 맛집을 찾아 줍니다. 회원이 모임을 열면 참여자는 QR로 참여해, 개인 링크에서 낼 금액과 계산 근거를 확인합니다. 모임장은 정산을 시작하지 않은 모임의 기록 마감이 가까워지거나, 자신이 결제자인 송금을 확인할 차례가 되면 알림을 받습니다. 정산을 마친 참여자가 남긴 평점은 다시 추천에 반영됩니다.

---

## ✨ 주요 기능

| 기능 | 설명 | 상세 |
|---|---|---|
| 🍶 페어링 추천 | 자리에 맞는 술과 안주 조합을 추천하고 피드백을 다음 추천에 반영합니다. | [페어링 추천](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/페어링-추천) |
| 🧾 술자리 정산 | 참여자가 QR로 참여해 낼 금액을 확인하고 송금합니다. | [모임과 정산](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/모임과-정산), [개인정보 보호](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/개인정보-보호) |
| 🔔 모임장 알림 | 기록 마감이 다가오거나 모임장이 결제자인 송금의 확인이 필요하면 알립니다. | [알림](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/알림) |
| 📍 맛집 검색 | 고른 안주를 곁들일 가게를 지역명으로 찾습니다. | [맛집 조회](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/맛집-조회) |

---

## 🛠 Tech Stack

| 분류 | 기술 스택 |
|------|-----------|
| **Application** | Java 25 / Spring Boot 4.0.10 / Gradle 9.5.1 |
| **Database & Cache** | PostgreSQL 17 (Hibernate JPA, Flyway) / Redis 8.8 |
| **Security** | Spring Security / JWT (jjwt 0.13.0) / Kakao, Google 로그인 |
| **External API** | NAVER API HUB 지역 검색 / Firebase Cloud Messaging |
| **API Docs** | springdoc-openapi (Swagger UI) |
| **Monitoring** | Actuator, Micrometer Prometheus / Grafana Alloy, Grafana Cloud |
| **Infra** | GCP (Compute Engine, Cloud SQL, Artifact Registry) / Terraform |
| **Deploy** | Docker Compose, Caddy / GitHub Actions (CI/CD) |
| **Testing & Lint** | JUnit 5 / Mockito / Testcontainers / K6 / Spotless (Google Java Format) |

---

## 📁 패키지 구조

도메인 주도 설계(DDD) 기반의 계층형 아키텍처를 단일 모듈, 도메인별 패키지 구조로 구성했습니다.

```text
Symphonia-Server/
├── src/main/java/com/symphonia/
│   ├── member/        # 회원
│   ├── auth/          # 로그인, 토큰 재발급, 로그아웃
│   ├── catalog/       # 술과 안주, 맛과 분류 값, 카탈로그 적재
│   ├── pairing/       # 자리에 맞는 술과 안주 조합 추천, 피드백
│   ├── gathering/     # 모임, 참여, 정산
│   ├── place/         # 안주를 곁들일 맛집 검색
│   ├── notification/  # 모임장 알림, 기기 토큰
│   ├── common/        # 공통 예외, 응답 포맷, 공유 애노테이션
│   └── global/        # Security, JPA, Swagger 등 기술 설정
├── src/main/resources/
│   ├── db/migration/  # Flyway 마이그레이션
│   └── import/        # 카탈로그 적재 규칙표, 매핑표, 영양 데이터
├── deploy/dev/        # dev 앱 VM의 Docker Compose, Caddy, 배포 스크립트
├── infra/             # dev 인프라의 Terraform과 운영 스크립트
├── docs/decisions/    # 설계 결정과 근거
├── k6/                # 부하테스트 스크립트
└── scripts/import/    # 카탈로그 원본 데이터 준비
```

도메인 패키지는 `domain`, `application`, `presentation`, `infrastructure` 계층으로 나눕니다.

---

## 💻 로컬 개발 환경 실행

JDK 25, Docker, Docker Compose 2.2.0 이상이 필요합니다.

### 1. 환경 변수 설정

프로젝트 루트에 `.env` 파일을 만듭니다.

| 변수 | 설명 |
|------|------|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | 로컬 PostgreSQL 설정 |
| `JWT_SECRET` | 액세스 토큰 서명 키 (32바이트 이상) |
| `GATHERING_MASTER_KEY` | 참여자 정보 암호화 키 (`openssl rand -base64 32`) |
| `KAKAO_APP_ID` | 카카오 로그인 앱 ID |
| `GOOGLE_CLIENT_ID` | 구글 로그인 웹 클라이언트 ID |
| `NAVER_LOCAL_SEARCH_CLIENT_ID`, `NAVER_LOCAL_SEARCH_CLIENT_SECRET` | NAVER API HUB 지역 검색 키 |
| `FCM_ENABLED`, `FCM_SERVICE_ACCOUNT` | 모임장 알림 발송 여부와 base64로 인코딩한 Firebase 서비스 계정 키 (로컬은 `false`면 키 없이 실행. dev와 prod는 발송이 켜져 있어 키가 없으면 기동에 실패) |

### 2. 애플리케이션 실행

PostgreSQL과 Redis 컨테이너는 실행할 때 `compose.yaml`로 자동 기동합니다.

```bash
set -a; source .env; set +a
./gradlew bootRun
```

### 3. 카탈로그 적재 (선택)

기본 시드 외의 술과 안주 데이터를 적재합니다. `curl`과 `jq`가 필요합니다. 2번과 같이 환경 변수를 불러온 셸에서 실행합니다.

```bash
./scripts/import/fetch-bjcp.sh
./gradlew importCatalog
```

### 4. 테스트

Testcontainers가 PostgreSQL과 Redis 컨테이너를 띄우므로 Docker가 실행 중이어야 하며, `.env`는 필요하지 않습니다.

```bash
./gradlew test
```

---

## 📚 Wiki

서비스와 설계에 대한 상세 내용은 [**Wiki**](https://github.com/chaiminwoo0223/Symphonia-Server/wiki)를 참고하세요.

- [아키텍처](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/아키텍처): 도메인 구성, 계층, 트랜잭션, 이벤트
- [API 설계](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/API-설계): 인증 헤더, 응답 형식, 에러 코드, 엔드포인트
- [모임과 정산](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/모임과-정산): 정산 흐름, 분담금 상태, 동시성
- [알림](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/알림): 알림 종류, 발송 실패 처리, 기기 토큰
- [페어링 추천](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/페어링-추천): 점수 계산과 피드백 집계
- [배포](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/배포): 블루그린 배포, 실패 대응, 되돌리기, 마이그레이션 호환
- [모니터링](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/모니터링): 지표 수집, 서비스 지표, 대시보드
- [협업 규칙](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/협업-규칙): 브랜치, 커밋, 리뷰, CI/CD
- [테스트와 성능](https://github.com/chaiminwoo0223/Symphonia-Server/wiki/테스트와-성능): 테스트 전략과 성능 개선 기록

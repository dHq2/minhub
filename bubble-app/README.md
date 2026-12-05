# 내폰에세희 말풍선 v0.8.1 (2026-12-03, 미구엘)

누가 폰을 쓰는 중인지 화면 위에 동그란 얼굴로 보여 주는 작은 앱. 보스 요청(12-03 10:31).

- 빨간 테두리: 화면을 쓰는 중(누르기·입력·앱 열기) — 보스는 잠깐 폰을 놓아 두기
- 파란 테두리: 뒤에서 일하는 중(문자·카톡 찾기, 파일) — 보스는 폰 써도 됨
- 얼굴을 누르면 [멈춰] [계속]. 고른 것은 앱 폴더 files/answers.txt 에 쌓이고, 폰 프로그램이 읽어 교환대·작업대에 알린다(폰 프로그램 쪽 연결은 다음 판).
- 끌어서 옮길 수 있고, 60초 동안 소식이 없으면 저절로 사라진다.

## 부르는 법 (폰 프로그램 → Shizuku 셸)
```
am start-foreground-service -n kr.naepon.bubble/.BubbleService -a kr.naepon.bubble.SHOW --es who 세라 --es what "화면 누르는 중" --es mode screen --ei ttl 60
am start-foreground-service -n kr.naepon.bubble/.BubbleService -a kr.naepon.bubble.HIDE --es who 세라
```

## 빌드
작업 공간에선 안드로이드 빌드 도구를 못 받아서 깃허브 Actions 로 만든다. 빌드 설정은 github-actions/build.yml 에 있다 — 저장소에 올릴 때 .github/workflows/build.yml 자리로 옮긴다(PC 폴더엔 원격 도구로 점(.) 폴더를 못 써서 이렇게 둠).
보스 깃허브에 비공개 저장소 하나 → 이 폴더 올리기 → Actions 가 app-debug.apk 를 만든다 → 폰에 설치 → 앱 한 번 열어 「다른 앱 위에 표시」 허용.

## 변경 기록
- v0.8.1 (2026-12-05 11:10): 켜기가 폰 프로그램을 못 켜던 버그 — Termux 에 시키는 bash -c 명령의 `pkill -f naepon-sehee/agent.py` 가 그 명령 줄 자신도 잡아 죽였다. 무늬를 `[n]aepon-sehee/agent.py` 로. Watchdog 다시 켜기도 같은 버그였다(그래서 감시가 한 번도 못 살렸음).
- v0.8 (2026-12-05 11:05): 세희 끄기·켜기(보스 10:53 「원버튼으로 세희를 아예 끈 버전 폰과 킨 버전 폰」). 앱 화면 버튼 둘 + 빠른 설정 타일 「세희」.
  OFF = Termux 에 mode=off·되살리기 예약 내림·폰 프로그램 끔 → 무선 디버깅·USB 디버깅·개발자 모드 끔(전 값 기억). ON = 개발자 모드·무선 디버깅 켬(USB 디버깅은 전 값) → 폰 프로그램 켬 → Shizuku 화면 열어 「시작」 한 번.
  설정을 만지려면 WRITE_SECURE_SETTINGS(폰 프로그램 1.7.6 이 설치 때 pm grant). OFF 동안 Watchdog 도 쉰다. 기록은 files/mode.log.
- v0.7 (2026-12-03 19:15): 단톡방 이름 — 카톡이 알림 본문엔 방 이름을 안 넣고(conversationTitle 없음, 폰 원본으로 확인) 대화 바로가기 이름에 둬서, 알림 순위 정보(getConversationShortcutInfo)에서 읽는다.
- v0.6 (2026-12-03 19:10): ① 카톡 알림 속 읽기(KakaoNotifListener) — 알림 안의 방 이름·메시지 목록(보낸 사람·시각)을 메시지마다 files/notif/kakao-날짜.jsonl 에. 15초 안에 연달아 온 것도 안 빠짐, 단톡방 이름도 남음(보스 18:49 「왜 이름을 못 볼까」). ② 폰 프로그램 감시(Watchdog) — 60초마다 127.0.0.1:47711 을 두드려 두 번 대답 없으면 Termux RUN_COMMAND 로 다시 켬(18:15 안드로이드 유령 프로세스 정리로 폰 프로그램이 죽은 일). 켜기: 알림 접근 허용 + RUN_COMMAND 허용 + Termux allow-external-apps.
- v0.5 (2026-12-03 17:05): 카톡 화면 읽기(접근성 KakaoReader) — 카톡 대화방이 화면에 뜨면 보이는 글자 칸을 files/kakao/snap-날짜.jsonl 에 적는다. 해석은 폰 프로그램 1.7.0. 보스가 보낸 톡도 보관함에 들어오게(보스 12-03 16:52·16:58 「그 범위로 괜찮아」). 켜기: 설정 → 접근성 → 설치된 앱 → 내폰에세희 카톡 읽기.
- v0.4 (2026-12-03 16:50): 정과장 얼굴(face_jung) 추가 — 글쓴이에 「정과장」이 들어가면 그 얼굴.
- v0.1 (2026-12-03): 첫 판. 얼굴 셋(세라·미구엘·세희, 클로드 공용 열쇠는 미구엘 얼굴), 빨강/파랑 테두리, 멈춰/계속, 끌기, 자동 사라짐.

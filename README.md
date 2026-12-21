# Shaftoli

<html>

<p><a href="files/Shaftoli.apk">데모 다운로드</a></p>

<h2>사용케이스</h2>
<img src="files/use_case.png" />

<h2>공정 흐름도</h2>
<img src="files/process_flow_diagram.png" width="100%"/>

<h2>엔터티 관계 다이어그램</h2>
<img src="files/entity_relationship_diagram.png" width="100%"/>

<h2>로그인, 가입</h2>
<img src="files/registration.png" width="100%"/>

<h2>이메일 확인</h2>
<img src="files/email_verification.png" width="100%"/>

<h2>채용 공고를 만드는 채용 담당자</h2>
<img src="files/recruiter_post.png" width="100%"/>

<h2>구직 활동을 하는 구직자</h2>
<img src="files/job_hunter_apply.png" width="100%"/>

<h2>구직자가 저장한 즐겨찾기, 입사지원 현황, 사용자 프로필</h2>
<img src="files/favorites_status_profile.png" width="100%"/>

<h2>채용 담당자가 후보자를 검토합니다. 유저 프로필</h2>
<img src="files/review_candidate.png" width="100%"/>

</html> 

<h2>Backend (PHP and MySQL)</h2>

<p>Since version 3.0 the app no longer uses Firebase Authentication or Cloud Firestore. Accounts and all data live in the Shaftoli backend in <a href="backend/README.md"><code>backend/</code></a>: a PHP REST API with a MySQL database. The README there explains how to set it up, run its tests, and every endpoint.</p>

<p>버전 3.0부터 앱은 Firebase 인증과 Firestore를 사용하지 않습니다. 계정과 데이터는 <code>backend/</code> 폴더의 PHP REST API와 MySQL 데이터베이스에 저장됩니다. 설정 방법은 <code>backend/README.md</code>를 참고하세요.</p>

<h2>New in 3.0</h2>

<ul>
<li><b>Push notifications</b> for new applicants, status changes, new messages and job alerts</li>
<li><b>Chat</b> between an applicant and the recruiter on each application</li>
<li><b>Resume upload</b>: job seekers attach a PDF to their profile, and recruiters open it from the application</li>
<li><b>Application status steps</b>: Applied, Reviewed, Interview, Offer (or Not selected)</li>
<li><b>Job alerts</b>: save a search, such as a category and a city, and get a notification for each new matching vacancy</li>
</ul>

<h2>Building the app</h2>

<p>The project builds with Android Gradle Plugin 9.5, Gradle 9.9, Kotlin 2.5 and JDK 17. Open it in a current Android Studio.</p>

<ul>
<li><b>Backend address:</b> the app talks to <code>http://10.0.2.2:8080/api/v1/</code> by default, which is a backend running on your computer as seen from the emulator. For a real server add <code>shaftoli.apiUrl=https://your-server/api/v1/</code> to <code>local.properties</code> or <code>gradle.properties</code>.</li>
<li><b>Push notifications:</b> these still go through Firebase Cloud Messaging, the only part of Firebase the app uses. <code>app/google-services.json</code> is not in the repository: download it from the Firebase console (Project settings, Your apps) and put it in the <code>app</code> folder before building. The backend needs that project's service account key too (see <code>backend/README.md</code>).</li>
</ul>

<p>최신 Android Studio에서 프로젝트를 여세요. 서버 주소는 <code>local.properties</code>의 <code>shaftoli.apiUrl</code>로 바꿀 수 있습니다. 푸시 알림은 Firebase Cloud Messaging을 사용하므로 빌드 전에 Firebase 콘솔에서 <code>google-services.json</code>을 받아 <code>app</code> 폴더에 넣으세요.</p>

<p>Accounts and data from the Firebase version are not carried over to the new database.</p>

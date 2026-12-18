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

<h2>Building the app (2026 update)</h2>

<p>The project now builds with Android Gradle Plugin 9.5, Gradle 9.9, Kotlin 2.5 and JDK 17. Open it in a current Android Studio.
<code>app/google-services.json</code> is not in the repository: download it from the Firebase console (Project settings, Your apps) and put it in the <code>app</code> folder before building.</p>

<p>최신 Android Studio에서 프로젝트를 여세요 (Android Gradle Plugin 9.5, Gradle 9.9, Kotlin 2.5, JDK 17). 빌드하기 전에 Firebase 콘솔에서 <code>google-services.json</code> 파일을 받아 <code>app</code> 폴더에 넣으세요.</p>

<h2>Firestore security rules</h2>

<p>The file <code>firestore.rules</code> makes sure each person can only read and change their own data: applications are visible only to the applicant and the recruiter, and only the recruiter who posted a vacancy can edit it. Deploy it with:</p>

<pre>firebase deploy --only firestore:rules</pre>

<p>Older versions of the app saved each user's password in their Firestore profile. The app no longer does this and deletes that field the next time each user logs in. To clean up every profile at once, delete the <code>password</code> field from the documents in <code>job_hunters</code> and <code>recruiters</code> in the Firebase console.</p>

<p><code>firestore.rules</code> 파일은 각 사용자가 자기 데이터만 읽고 수정할 수 있도록 합니다. 위 명령으로 배포하세요. 이전 버전은 사용자 비밀번호를 Firestore 프로필에 저장했습니다. 새 버전은 더 이상 저장하지 않으며, 사용자가 다음에 로그인할 때 해당 필드를 삭제합니다.</p>

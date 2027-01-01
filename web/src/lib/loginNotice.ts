// 로그인 화면 위쪽 안내 (다른 화면에서 location.state로 넘긴다)

export interface LoginNoticeState {
  signedUp?: boolean;
  passwordReset?: boolean;
  /** 학생 본인 가입 완료: 만든 아이디 */
  studentSignedUp?: string;
  /** 학생 본인이 비밀번호를 바꿈 (모든 기기 로그아웃) */
  studentPasswordChanged?: boolean;
  /** 학생 본인이 계정을 지움 */
  studentAccountDeleted?: boolean;
}

export function loginNotice(state: LoginNoticeState | null): string | null {
  if (state?.studentAccountDeleted) return '학생 계정을 지웠어요. 그동안 이용해 주셔서 고마워요.';
  if (state?.studentPasswordChanged) return '비밀번호가 바뀌었어요. 모든 기기에서 로그아웃되었으니 새 비밀번호로 로그인해 주세요.';
  if (state?.studentSignedUp) return `학생 계정이 만들어졌어요. 아이디 ${state.studentSignedUp}(으)로 로그인하세요.`;
  if (state?.passwordReset) return '비밀번호가 바뀌었어요. 모든 기기에서 로그아웃되었어요.';
  if (state?.signedUp) return '회원가입이 완료되었어요. 로그인하면 메일로 받은 인증 코드를 입력하는 화면으로 이어져요.';
  return null;
}

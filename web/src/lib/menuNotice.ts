// "메뉴가 바뀌었어요" 안내를 이미 봤는지 (localStorage). 저장소를 못 쓰면(사생활 보호 모드 등)
// 매번 띄우지 않도록 본 것으로 친다

const KEY = 'hr-reward.menu-notice.v1';

export function readMenuNoticeSeen(): boolean {
  try {
    return window.localStorage.getItem(KEY) === 'seen';
  } catch {
    return true;
  }
}

export function saveMenuNoticeSeen(): void {
  try {
    window.localStorage.setItem(KEY, 'seen');
  } catch {
    // 저장하지 못해도 이번 화면에서는 닫는다
  }
}

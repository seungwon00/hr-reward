import { MAILPIT_URL } from './env';

/** 이 주소로 온 가장 최근 인증 코드 메일의 6자리 코드. 메일은 비동기로 가므로 최대 15초 기다린다 (scripts/seed-local.sh와 같은 방식) */
export async function verificationCode(email: string): Promise<string> {
  const query = encodeURIComponent(`to:"${email}" subject:"인증 코드"`);
  for (let i = 0; i < 30; i++) {
    const search = await fetch(`${MAILPIT_URL}/api/v1/search?limit=1&query=${query}`);
    if (!search.ok) throw new Error(`Mailpit search HTTP ${search.status}`);
    const id: string | undefined = (await search.json()).messages?.[0]?.ID;
    if (id) {
      const message = await (await fetch(`${MAILPIT_URL}/api/v1/message/${id}`)).json();
      const code = />(\d{6})</.exec(message.HTML ?? '')?.[1];
      if (code) return code;
    }
    await new Promise((r) => setTimeout(r, 500));
  }
  throw new Error(`${email}로 온 인증 코드 메일이 없습니다`);
}

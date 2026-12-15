import React, { useEffect, useState } from 'react';
import type { ErrorView } from '@/api/errorMessage';
import {
  addKioskDevice, getKioskDevices, reissuePairingCode, revokeKioskDevice, unlockKioskDevice, type KioskDevice,
  type KioskDeviceStatus, type KioskPairingCode,
} from '@/api/kiosk';
import { INPUT } from '@/components/coupon/coupon-shared';
import { Panel } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { dayLabel } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';

const DEVICE_STATUS_LABEL: Record<KioskDeviceStatus, string> = {
  PAIRING: '연결 대기',
  ACTIVE: '사용 중',
  LOCKED: '잠김',
  REVOKED: '사용 중지',
};

const when = (value: string | null) => (value ? `${dayLabel(value.slice(0, 10))} ${value.slice(11, 16)}` : '-');

/**
 * 출석 태블릿 관리 (원장·실장): 추가하면 10분짜리 1회용 연결 코드가 나온다. 태블릿에서 /kiosk를 열고 입력하면 연결.
 * 잠김(PIN 실패 누적)은 여기서 풀고, 잃어버린 태블릿은 사용 중지한다 (바로 끊긴다)
 */
export function KioskDevicesPanel({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [devices, setDevices] = useState<KioskDevice[] | null>(null);
  const [issued, setIssued] = useState<KioskPairingCode | null>(null);
  const [name, setName] = useState('입구 태블릿');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let ignore = false;
    getKioskDevices(storeId)
      .then((result) => !ignore && setDevices(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, version]);

  const run = async (action: () => Promise<void>) => {
    setBusy(true);
    setError(null);
    try {
      await action();
      setVersion((v) => v + 1);
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const add = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void run(async () => {
      setIssued(await addKioskDevice(storeId, name.trim()));
      setName('');
    });
  };

  const revoke = async (device: KioskDevice) => {
    if (!(await confirm({
      title: `${device.name} 사용을 멈출까요?`,
      description: '이 태블릿은 바로 연결이 끊겨요. 다시 쓰려면 태블릿을 새로 추가해 연결하세요.',
      confirmLabel: '사용 중지', danger: true,
    }))) return;
    void run(async () => {
      await revokeKioskDevice(storeId, device.deviceId);
      if (issued?.device.deviceId === device.deviceId) setIssued(null);
    });
  };

  return (
    <div id="kiosk-devices">
      <Panel title="출석 태블릿">
        {confirmDialog}
        <div className="flex flex-col gap-4">
          <p className="text-sm text-muted-foreground">
            학생은 입구 태블릿에 PIN을 눌러 등원·하원해요. 태블릿 브라우저에서 <span className="font-mono text-foreground">/kiosk</span>를 열고 연결 코드를 입력하세요.
            태블릿은 원장님 눈에 보이는 곳에 두세요.
          </p>
          {issued && <PairingCodeNotice issued={issued} onClose={() => setIssued(null)} />}
          <form className="flex flex-wrap items-end gap-3" onSubmit={add}>
            <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              <label htmlFor="kiosk-device-name">태블릿 이름</label>
              <input id="kiosk-device-name" value={name} onChange={(e) => setName(e.target.value)} maxLength={30}
                className={`${INPUT} text-foreground`} />
            </div>
            <button type="submit" disabled={busy || name.trim() === ''} className={buttonStyles.primarySmall}>태블릿 추가</button>
          </form>
          <FormError message={error?.message} details={error?.details} />
          {devices === null && !error && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
          {devices?.length === 0 && <p className="text-sm text-muted-foreground">아직 연결한 태블릿이 없어요.</p>}
          <ul className="flex flex-col gap-2">
            {devices?.map((d) => (
              <li key={d.deviceId} className="flex flex-wrap items-center gap-3 rounded-2xl border border-border px-4 py-3 text-sm"
                data-testid="kiosk-device">
                <span className="font-medium">{d.name}</span>
                <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${d.status === 'LOCKED'
                  ? 'bg-destructive/10 text-destructive' : d.status === 'ACTIVE'
                    ? 'bg-emerald-500/10 text-emerald-700 dark:text-emerald-300' : 'bg-foreground/5 text-muted-foreground'}`}>
                  {DEVICE_STATUS_LABEL[d.status]}
                </span>
                <span className="text-xs text-muted-foreground">
                  {d.status === 'PAIRING' && `코드 만료 ${when(d.pairingExpiresAt)}`}
                  {(d.status === 'ACTIVE' || d.status === 'LOCKED') && `마지막 접속 ${when(d.lastSeenAt)}`}
                  {d.status === 'LOCKED' && ` · 잠김 ${when(d.lockedAt)}`}
                  {d.status === 'REVOKED' && `중지 ${when(d.revokedAt)}`}
                </span>
                {d.status !== 'REVOKED' && (
                  <span className="ml-auto flex flex-wrap gap-2">
                    {d.status === 'LOCKED' && (
                      <button type="button" disabled={busy} className={buttonStyles.primarySmall}
                        onClick={() => void run(async () => {
                          await unlockKioskDevice(storeId, d.deviceId);
                        })}>잠금 해제</button>
                    )}
                    {(d.status === 'PAIRING' || d.status === 'ACTIVE') && (
                      <button type="button" disabled={busy} className={buttonStyles.secondary}
                        onClick={() => void run(async () => setIssued(await reissuePairingCode(storeId, d.deviceId)))}>
                        {d.status === 'PAIRING' ? '코드 다시 받기' : '다시 연결'}
                      </button>
                    )}
                    <button type="button" disabled={busy} className={buttonStyles.danger} onClick={() => void revoke(d)}>
                      사용 중지
                    </button>
                  </span>
                )}
              </li>
            ))}
          </ul>
        </div>
      </Panel>
    </div>
  );
}

export function PairingCodeNotice({ issued, onClose }: { issued: KioskPairingCode; onClose: () => void }) {
  const code = issued.pairingCode;
  return (
    <section role="status" className="flex flex-col gap-2 rounded-2xl bg-violet-500/10 p-4" data-testid="pairing-code">
      <p className="text-sm font-medium">{issued.device.name} 연결 코드</p>
      <p className="font-mono text-3xl font-semibold tracking-[0.25em]">{code.slice(0, 4)}-{code.slice(4)}</p>
      <p className="text-xs text-muted-foreground">
        {when(issued.expiresAt)}까지 한 번만 쓸 수 있어요. 이 화면을 닫으면 다시 볼 수 없어요 (필요하면 새로 받으세요).
      </p>
      <button type="button" className={`${buttonStyles.secondary} self-start`} onClick={onClose}>닫기</button>
    </section>
  );
}

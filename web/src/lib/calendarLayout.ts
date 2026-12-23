// 시간 축 달력(WeekTimeGrid) 배치 계산. 시각은 0시부터의 분(0~1440)만 다룬다 (날짜·타임존은 부르는 쪽에서 정한다)

export const DAY_MINUTES = 24 * 60;

/** 시간 축에 놓을 일정 하나. 열(columnKey)은 날짜("2026-12-21")나 요일("1") 등 부르는 쪽이 정한다 */
export interface TimeBlock {
  id: string | number;
  columnKey: string;
  /** 시작(분). 0 이상 */
  startMin: number;
  /** 끝(분). 다음 날로 넘어가는 일정은 부르는 쪽에서 1440(그날 24시)으로 자른다 */
  endMin: number;
}

/** "HH:mm" 또는 "...THH:mm:ss" → 분 */
export function minutesOf(time: string): number {
  const hhmm = time.includes('T') ? time.slice(11, 16) : time.slice(0, 5);
  return Number(hhmm.slice(0, 2)) * 60 + Number(hhmm.slice(3, 5));
}

/**
 * 보여 줄 시간 범위(시): 일정이 있는 시간대 앞뒤로 1시간 여유. 일정이 없으면 기본 범위.
 * 예) 14:00~20:30 일정 → 13시~22시
 */
export function hourRange(blocks: TimeBlock[], fallback: [number, number] = [9, 18]): { startHour: number; endHour: number } {
  if (blocks.length === 0) return { startHour: fallback[0], endHour: fallback[1] };
  const first = Math.min(...blocks.map((b) => b.startMin));
  const last = Math.max(...blocks.map((b) => b.endMin));
  return {
    startHour: Math.max(0, Math.floor(first / 60) - 1),
    endHour: Math.min(24, Math.ceil(last / 60) + 1),
  };
}

/** 겹치는 일정끼리 나란히: lane = 몇 번째 칸(0부터), lanes = 그 겹침 묶음의 칸 수 */
export interface Lane {
  lane: number;
  lanes: number;
}

/**
 * 겹치는 일정을 나란히 놓는다. 열(columnKey)마다 따로, 그 안에서도 서로 이어서 겹치는 일정들(묶음)끼리만 칸을 나눈다.
 * 묶음 안에서는 시작 순으로 비어 있는 가장 왼쪽 칸에 넣는다. 안 겹치는 일정은 혼자 한 칸(열 폭 전체).
 * 맞닿는 것(13시 끝, 13시 시작)은 겹침이 아니다
 */
export function layoutLanes(blocks: TimeBlock[]): Map<TimeBlock['id'], Lane> {
  const result = new Map<TimeBlock['id'], Lane>();
  const byColumn = new Map<string, TimeBlock[]>();
  for (const b of blocks) byColumn.set(b.columnKey, [...(byColumn.get(b.columnKey) ?? []), b]);
  for (const column of byColumn.values()) layoutColumn(column, result);
  return result;
}

function layoutColumn(blocks: TimeBlock[], result: Map<TimeBlock['id'], Lane>) {
  const sorted = [...blocks].sort((a, b) => a.startMin - b.startMin || b.endMin - a.endMin);
  let cluster: { block: TimeBlock; lane: number }[] = [];
  let clusterEnd = -1;
  const flush = () => {
    const lanes = Math.max(1, ...cluster.map((c) => c.lane + 1));
    for (const c of cluster) result.set(c.block.id, { lane: c.lane, lanes });
    cluster = [];
  };
  for (const block of sorted) {
    if (cluster.length > 0 && block.startMin >= clusterEnd) flush();
    const laneEnds: number[] = [];
    for (const c of cluster) laneEnds[c.lane] = Math.max(laneEnds[c.lane] ?? 0, c.block.endMin);
    let lane = 0;
    while (laneEnds[lane] !== undefined && laneEnds[lane] > block.startMin) lane++;
    cluster.push({ block, lane });
    clusterEnd = cluster.length === 1 ? block.endMin : Math.max(clusterEnd, block.endMin);
  }
  if (cluster.length > 0) flush();
}

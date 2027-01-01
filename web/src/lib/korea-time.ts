/** 한국 시간 계산. 날짜는 `2027-01-05`, 시각은 그날 0시부터 센 분으로 다룬다. */
const OFFSET = 9 * 60 * 60 * 1000;
const MINUTE = 60 * 1000;
const DAY = 24 * 60 * MINUTE;
const WEEKDAYS = "일월화수목금토";

const two = (value: number) => String(value).padStart(2, "0");
/** 한국의 달력과 시계가 가리키는 값을 UTC 자리에 담는다. 컴퓨터의 시간대에 영향받지 않는다. */
const toKorea = (instant: string | number) => new Date(new Date(instant).getTime() + OFFSET);

export const koreaDay = (instant: string | number = Date.now()) =>
  toKorea(instant).toISOString().slice(0, 10);

export function koreaMinutes(instant: string | number = Date.now()): number {
  const korea = toKorea(instant);
  return korea.getUTCHours() * 60 + korea.getUTCMinutes();
}

export const addDays = (day: string, count: number) =>
  new Date(Date.parse(day) + count * DAY).toISOString().slice(0, 10);

/** 일요일이 0이다. */
export const weekdayOf = (day: string) => new Date(day).getUTCDay();
export const weekdayLabel = (day: string) => WEEKDAYS[weekdayOf(day)];

/** 있는 날짜인지. `2027-02-30`은 아니다. */
export const isDay = (value: string) =>
  /^\d{4}-\d{2}-\d{2}$/.test(value) &&
  !Number.isNaN(Date.parse(value)) &&
  addDays(value, 0) === value;

/** API에 보내는 시각. 분은 하루를 넘겨도 된다. */
export const instantOf = (day: string, minutes: number) =>
  new Date(Date.parse(day) + minutes * MINUTE - OFFSET).toISOString().replace(".000Z", "Z");

export const clockLabel = (minutes: number) => `${two(Math.floor(minutes / 60))}:${two(minutes % 60)}`;

/** `01/05` */
export const shortDate = (day: string) => day.slice(5).replace("-", "/");

/** `1월 5일` */
export const dateLabel = (day: string) => `${Number(day.slice(5, 7))}월 ${Number(day.slice(8))}일`;

/** `수 12/30 14:00~17:00`. 자정을 넘기면 끝에 `다음 날`을 붙인다. */
export function periodLabel(startAt: string, endAt: string): string {
  const [start, end] = [koreaDay(startAt), koreaDay(endAt)];
  const times = [startAt, endAt].map((instant) => clockLabel(koreaMinutes(instant)));
  return `${weekdayLabel(start)} ${shortDate(start)} ${times[0]}~${start === end ? "" : "다음 날 "}${times[1]}`;
}

/**
 * MY → 문제 신고 (android ui/ProblemReport.kt): a mail to the team with a subject that names the version and a body
 * that asks what happened and carries the version and the browser. Nothing is sent until the reader sends the mail.
 */
export const REPORT_EMAIL: string = import.meta.env.VITE_REPORT_EMAIL || 'najaga0403@gmail.com'

export interface ProblemReportInfo {
  version: string
  browser: string
  screen: string
  language: string
}

export function currentReportInfo(): ProblemReportInfo {
  return {
    version: `웹 (${import.meta.env.MODE})`,
    browser: navigator.userAgent,
    screen: `${window.innerWidth}×${window.innerHeight}`,
    language: navigator.language,
  }
}

export function problemReportSubject(info: ProblemReportInfo) {
  return `[FrameLESS 문제 신고] ${info.version}`
}

export function problemReportBody(info: ProblemReportInfo) {
  return [
    '어떤 문제가 있었나요?',
    '',
    '',
    "어느 화면에서 무엇을 하다가 생겼나요? (예: 경제 기사 비교 화면에서 '원 기사 바로가기'를 눌렀을 때)",
    '',
    '',
    '다시 해도 똑같이 생기나요? (예 / 아니오)',
    '',
    '',
    '화면을 캡처해 첨부해 주시면 원인을 찾는 데 도움이 돼요.',
    '',
    '─ 아래 정보는 지우지 말아 주세요 ─',
    `앱 버전: ${info.version}`,
    `브라우저: ${info.browser}`,
    `화면: ${info.screen} · 언어: ${info.language}`,
  ].join('\n')
}

export function problemReportHref(info: ProblemReportInfo = currentReportInfo(), email = REPORT_EMAIL) {
  return `mailto:${email}?subject=${encodeURIComponent(problemReportSubject(info))}&body=${encodeURIComponent(problemReportBody(info))}`
}

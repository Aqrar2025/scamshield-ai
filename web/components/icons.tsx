/** Line icons, drawn on a 24 by 24 grid. */
const PATHS = {
  message: <><path d="M4 5h16a1.5 1.5 0 0 1 1.5 1.5v9A1.5 1.5 0 0 1 20 17h-8.5L7 20.5V17H4a1.5 1.5 0 0 1-1.5-1.5v-9A1.5 1.5 0 0 1 4 5z" /><path d="M7 9.2h10M7 12.8h6" /></>,
  link: <><path d="M10 14a4.2 4.2 0 0 0 6 .3l3.2-3.2a4.2 4.2 0 0 0-6-6L11.8 6.5" /><path d="M14 10a4.2 4.2 0 0 0-6-.3l-3.2 3.2a4.2 4.2 0 0 0 6 6l1.4-1.4" /></>,
  phone: <path d="M6.2 3.5h3l1.6 4.3-2 1.5a11.5 11.5 0 0 0 5.9 5.9l1.5-2 4.3 1.6v3a2 2 0 0 1-2.2 2A16.6 16.6 0 0 1 4.2 5.7a2 2 0 0 1 2-2.2z" />,
  qr: <><path d="M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4z" /><path d="M14 14h2.5v2.5M20 14v2.5M14 20h2.5M20 20v-1" /></>,
  app: <><rect x="6.5" y="2.5" width="11" height="19" rx="2.2" /><path d="M12 7.5v5.5M9.6 10.8 12 13.2l2.4-2.4M10.5 18.2h3" /></>,
  wifi: <><path d="M2.8 9.2a13.4 13.4 0 0 1 18.4 0M6 12.8a8.8 8.8 0 0 1 12 0M9.2 16.3a4.2 4.2 0 0 1 5.6 0" /><path d="M12 19.6v.1" /></>,
  browser: <><rect x="3" y="4.5" width="18" height="15" rx="2" /><path d="M3 9h18M6.2 6.8v.1M8.8 6.8v.1" /></>,
  flag: <path d="M5 21V4M5 4.5h11.5l-2 4 2 4H5" />,
  speech: <><path d="M12 3.5c5 0 9 3.3 9 7.5s-4 7.5-9 7.5c-.9 0-1.800-.1-2.600-.3L5 20.500l.8-3.600C4 15.500 3 13.400 3 11c0-4.200 4-7.500 9-7.500z" /><path d="M8.500 13.500 10.700 8l2.200 5.500M9.200 11.900h3M15.500 9.500v4" /></>,
  shield: <><path d="M12 3c2.5 1.900 5.300 3 8.300 3.300.4 6.700-2 12-8.300 15-6.300-3-8.700-8.300-8.300-15C6.700 6 9.500 4.900 12 3z" /><path d="M8.600 12.200l2.400 2.400 4.400-4.800" /></>,
  menu: <path d="M4 7h16M4 12h16M4 17h16" />, close: <path d="M6 6l12 12M18 6 6 18" />, arrow: <path d="M5 12h14M13 6l6 6-6 6" />,
};
export function Icon({ name, size = 24 }: { name: keyof typeof PATHS; size?: number }) {
  return <svg className="icon" width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{PATHS[name]}</svg>;
}

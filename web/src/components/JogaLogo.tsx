export function JogaLogo({ size = 34 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 108 108" aria-hidden="true">
      <defs>
        <linearGradient id="jogaGrad" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#34D399" />
          <stop offset="52%" stopColor="#22C55E" />
          <stop offset="100%" stopColor="#15803D" />
        </linearGradient>
      </defs>
      <rect width="108" height="108" rx="26" fill="url(#jogaGrad)" />
      <path d="M54,34 L73,47.8 L65.7,70 L42.3,70 L35,47.8 Z" fill="#0A381F" fillOpacity="0.44" />
      <circle cx="54" cy="54" r="35" fill="none" stroke="#fff" strokeWidth="4.6" />
      <path d="M54,34 L73,47.8 L65.7,70 L42.3,70 L35,47.8 Z" fill="none" stroke="#fff" strokeWidth="3.2" strokeLinejoin="round" />
      <path
        d="M54,34 L54,25 M43,20 L54,25 L65,20 M73,47.8 L81,45 M82,34 L81,45 L89,54 M65.7,70 L70,76 M81,74 L70,76 L64,86 M42.3,70 L38,76 M44,86 L38,76 L27,74 M35,47.8 L27,45 M19,54 L27,45 L26,34"
        fill="none"
        stroke="#fff"
        strokeWidth="3"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <path d="M48.5,46.8 L63.5,55.2 L48.5,63.6 Z" fill="#fff" stroke="#fff" strokeWidth="3" strokeLinejoin="round" />
    </svg>
  );
}

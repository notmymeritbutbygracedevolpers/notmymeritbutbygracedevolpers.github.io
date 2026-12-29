/* Flat spot illustrations drawn for this app (no third-party art). Colours come from CSS variables so they follow the subject colour and dark mode. */
window.ILLUS = (function () {
  const S = (vb, body, label) => `<svg class="ill" viewBox="${vb}" role="img" aria-label="${label}" xmlns="http://www.w3.org/2000/svg">${body}</svg>`;
  const A = {
    home: () => S('0 0 240 170', `
      <circle cx="150" cy="78" r="66" fill="var(--i1)"/>
      <circle cx="58" cy="40" r="8" fill="var(--i2)"/><circle cx="210" cy="24" r="5" fill="var(--i4)"/>
      <rect x="22" y="138" width="200" height="9" rx="4.5" fill="var(--i2)"/>
      <rect x="38" y="104" width="60" height="12" rx="3" fill="var(--i3)"/><rect x="44" y="92" width="52" height="12" rx="3" fill="var(--i4)"/><rect x="40" y="116" width="62" height="22" rx="3" fill="var(--i2)"/>
      <rect x="47" y="121" width="40" height="3" rx="1.5" fill="var(--ip)" opacity=".8"/>
      <path d="M112 136 L112 92 Q136 84 160 94 L160 138 Q136 128 112 136Z" fill="var(--ip)" stroke="var(--i3)" stroke-width="2.5" stroke-linejoin="round"/>
      <path d="M208 136 L208 92 Q184 84 160 94 L160 138 Q184 128 208 136Z" fill="var(--ip)" stroke="var(--i3)" stroke-width="2.5" stroke-linejoin="round"/>
      <path d="M121 104h28M121 113h28M121 122h20M169 104h28M169 113h28M169 122h18" stroke="var(--i2)" stroke-width="3" stroke-linecap="round"/>
      <rect x="150" y="22" width="56" height="50" rx="10" fill="var(--ip)" stroke="var(--i3)" stroke-width="2.5"/>
      <rect x="150" y="22" width="56" height="14" rx="7" fill="var(--i3)"/><rect x="150" y="30" width="56" height="6" fill="var(--i3)"/>
      <path d="M165 54l8 8 16-16" fill="none" stroke="var(--i4)" stroke-width="4.5" stroke-linecap="round" stroke-linejoin="round"/>
      <circle cx="162" cy="18" r="3" fill="var(--i3)"/><circle cx="194" cy="18" r="3" fill="var(--i3)"/>
      <path d="M100 66 q-10-22 6-34 q4 20-6 34Z" fill="var(--i3)" opacity=".85"/><path d="M100 66 q14-16 30-10 q-12 16-30 10Z" fill="var(--i2)"/>`, 'Books, a planner and a checked calendar'),
    CHN: () => S('0 0 200 140', `
      <circle cx="110" cy="70" r="58" fill="var(--i1)"/>
      <rect x="18" y="114" width="168" height="8" rx="4" fill="var(--i2)"/>
      <path d="M34 114V78l26-20 26 20v36Z" fill="var(--ip)" stroke="var(--i3)" stroke-width="2.5" stroke-linejoin="round"/>
      <path d="M28 82l32-26 32 26" fill="none" stroke="var(--i3)" stroke-width="4" stroke-linecap="round" stroke-linejoin="round"/>
      <rect x="52" y="94" width="16" height="20" rx="3" fill="var(--i2)"/>
      <path d="M120 114V70l24-18 24 18v44Z" fill="var(--ip)" stroke="var(--i3)" stroke-width="2.5" stroke-linejoin="round"/>
      <rect x="135" y="74" width="18" height="18" rx="3" fill="var(--i3)"/><path d="M144 77v12M138 83h12" stroke="var(--ip)" stroke-width="3" stroke-linecap="round"/>
      <circle cx="100" cy="92" r="8" fill="var(--i4)"/><path d="M88 114q0-14 12-14t12 14Z" fill="var(--i4)"/>
      <path d="M96 34c-6-8-20-2-14 8l14 12 14-12c6-10-8-16-14-8Z" fill="var(--i3)"/>`, 'Village houses, a health centre and a community worker'),
    NR: () => S('0 0 200 140', `
      <circle cx="96" cy="70" r="58" fill="var(--i1)"/>
      <rect x="22" y="22" width="120" height="96" rx="12" fill="var(--ip)" stroke="var(--i3)" stroke-width="2.5"/>
      <rect x="38" y="78" width="14" height="28" rx="3" fill="var(--i2)"/><rect x="58" y="62" width="14" height="44" rx="3" fill="var(--i3)"/><rect x="78" y="48" width="14" height="58" rx="3" fill="var(--i3)"/><rect x="98" y="68" width="14" height="38" rx="3" fill="var(--i2)"/>
      <path d="M34 58q30-40 58-14t40-6" fill="none" stroke="var(--i4)" stroke-width="3.5" stroke-linecap="round"/>
      <circle cx="150" cy="86" r="24" fill="var(--ip)" stroke="var(--i3)" stroke-width="6"/>
      <path d="M167 104l18 18" stroke="var(--i3)" stroke-width="9" stroke-linecap="round"/>
      <path d="M138 92q12-22 24 0" fill="none" stroke="var(--i4)" stroke-width="3" stroke-linecap="round"/>`, 'A bar chart, a curve and a magnifying glass'),
    OBG: () => S('0 0 200 140', `
      <circle cx="104" cy="70" r="58" fill="var(--i1)"/>
      <circle cx="84" cy="40" r="15" fill="var(--i3)"/>
      <path d="M58 124c0-34 10-60 26-66 16 6 30 24 34 44 2 10-4 22-14 22Z" fill="var(--i2)"/>
      <circle cx="104" cy="92" r="20" fill="var(--ip)" stroke="var(--i3)" stroke-width="2.5"/>
      <circle cx="104" cy="86" r="6" fill="var(--i4)"/><path d="M95 102q9-10 18 0" fill="var(--i4)"/>
      <path d="M150 40c-5-7-17-2-12 7l12 10 12-10c5-9-7-14-12-7Z" fill="var(--i3)"/>
      <circle cx="160" cy="98" r="5" fill="var(--i4)"/><circle cx="40" cy="60" r="4" fill="var(--i3)" opacity=".6"/>`, 'A mother holding her newborn baby'),
    predict: () => S('0 0 200 140', `
      <circle cx="100" cy="70" r="58" fill="var(--i1)"/>
      <circle cx="84" cy="74" r="40" fill="var(--ip)" stroke="var(--i3)" stroke-width="3"/><circle cx="84" cy="74" r="27" fill="var(--i2)"/><circle cx="84" cy="74" r="14" fill="var(--ip)"/><circle cx="84" cy="74" r="6" fill="var(--i3)"/>
      <path d="M84 74l62-46" stroke="var(--i4)" stroke-width="5" stroke-linecap="round"/><path d="M140 22l14 2-4 12" fill="none" stroke="var(--i4)" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/>
      <rect x="134" y="80" width="12" height="36" rx="3" fill="var(--i2)"/><rect x="152" y="66" width="12" height="50" rx="3" fill="var(--i3)"/><rect x="170" y="90" width="12" height="26" rx="3" fill="var(--i2)"/>
      <path d="M40 22l4 8 8 4-8 4-4 8-4-8-8-4 8-4Z" fill="var(--i4)"/>`, 'A target with an arrow in the centre and a bar chart'),
    model: () => S('0 0 200 140', `
      <circle cx="100" cy="70" r="58" fill="var(--i1)"/>
      <rect x="62" y="20" width="76" height="104" rx="10" fill="var(--ip)" stroke="var(--i3)" stroke-width="2.5"/>
      <rect x="82" y="12" width="36" height="16" rx="6" fill="var(--i3)"/>
      <path d="M76 50l6 6 10-12M76 78l6 6 10-12M76 106l6 6 10-12" fill="none" stroke="var(--i4)" stroke-width="3.5" stroke-linecap="round" stroke-linejoin="round"/>
      <path d="M100 50h26M100 78h26M100 106h18" stroke="var(--i2)" stroke-width="5" stroke-linecap="round"/>
      <circle cx="160" cy="40" r="14" fill="var(--i4)"/><path d="M160 32v9l6 4" fill="none" stroke="var(--ip)" stroke-width="3" stroke-linecap="round"/>`, 'A checklist on a clipboard and a clock'),
    archive: () => S('0 0 200 140', `
      <circle cx="100" cy="70" r="58" fill="var(--i1)"/>
      <rect x="56" y="34" width="80" height="90" rx="8" fill="var(--i2)" transform="rotate(-8 96 79)"/>
      <rect x="62" y="28" width="80" height="92" rx="8" fill="var(--ip)" stroke="var(--i3)" stroke-width="2.5"/>
      <path d="M76 50h52M76 62h52M76 74h40M76 86h52M76 98h30" stroke="var(--i2)" stroke-width="4" stroke-linecap="round"/>
      <rect x="120" y="92" width="44" height="24" rx="6" fill="var(--i3)"/><path d="M130 104h24" stroke="var(--ip)" stroke-width="3" stroke-linecap="round"/>`, 'A stack of question papers'),
    empty: () => S('0 0 200 120', `
      <circle cx="100" cy="62" r="46" fill="var(--i1)"/><rect x="70" y="40" width="60" height="46" rx="8" fill="var(--ip)" stroke="var(--i3)" stroke-width="2.5"/>
      <path d="M82 58h36M82 70h24" stroke="var(--i2)" stroke-width="4" stroke-linecap="round"/>`, 'An empty page')
  };
  return { svg: (name) => (A[name] ? A[name]() : '') };
})();

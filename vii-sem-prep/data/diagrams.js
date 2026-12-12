/* Original labelled teaching diagrams (drawn for this app). Colours use CSS variables so they work in light and dark themes. */
window.DIAGRAMS = {
  fetal_skull: { cap: 'Fetal skull – vault seen from above (sutures & fontanelles)', svg: `
<svg style="paint-order:stroke" viewBox="0 0 520 470" role="img" aria-label="Fetal skull vault showing sutures and fontanelles">
<ellipse cx="260" cy="235" rx="150" ry="200" fill="var(--cs)" stroke="var(--c)" stroke-width="3"/>
<path d="M260 35 L260 435" stroke="var(--c)" stroke-width="2.5" stroke-dasharray="7 5"/>
<path d="M118 165 Q260 205 402 165" stroke="var(--c)" stroke-width="2.5" fill="none" stroke-dasharray="7 5"/>
<path d="M150 360 L260 330 L370 360" stroke="var(--c)" stroke-width="2.5" fill="none" stroke-dasharray="7 5"/>
<path d="M260 150 L292 190 L260 232 L228 190 Z" fill="var(--card)" stroke="var(--c)" stroke-width="3"/>
<path d="M260 318 L282 345 L238 345 Z" fill="var(--card)" stroke="var(--c)" stroke-width="3"/>
<g font-size="13" fill="var(--ink)" font-weight="700" stroke="var(--card2)" stroke-width="4" stroke-linejoin="round" style="paint-order:stroke">
<text x="260" y="25" text-anchor="middle">FRONT (sinciput)</text><text x="260" y="458" text-anchor="middle">BACK (occiput)</text>
<text x="300" y="110">Frontal suture</text><text x="300" y="196">Anterior fontanelle (bregma)</text>
<text x="300" y="214" font-weight="400" fill="var(--ink2)">diamond · 4 sutures · closes ~18 mo</text>
<text x="412" y="160">Coronal suture</text><text x="268" y="275">Sagittal suture</text>
<text x="292" y="342">Posterior fontanelle (lambda)</text><text x="292" y="360" font-weight="400" fill="var(--ink2)">triangle · 3 sutures · closes 6–8 wk</text>
<text x="378" y="380">Lambdoid suture</text>
<text x="150" y="110" text-anchor="middle">Frontal</text><text x="150" y="128" text-anchor="middle">bone</text>
<text x="175" y="260" text-anchor="middle">Parietal</text><text x="345" y="260" text-anchor="middle" opacity=".0">.</text>
<text x="260" y="410" text-anchor="middle">Occipital bone</text>
<text x="190" y="290" text-anchor="middle" font-weight="400" fill="var(--ink2)">(biparietal 9.5 cm)</text>
</g></svg>` },

  pelvis_brim: { cap: 'Pelvic brim (inlet) of a gynaecoid pelvis with diameters', svg: `
<svg style="paint-order:stroke" viewBox="0 0 520 400" role="img" aria-label="Pelvic inlet diameters">
<ellipse cx="260" cy="200" rx="200" ry="150" fill="var(--cs)" stroke="var(--c)" stroke-width="3"/>
<line x1="260" y1="50" x2="260" y2="350" stroke="#DB2777" stroke-width="3"/>
<line x1="60" y1="200" x2="460" y2="200" stroke="#2563EB" stroke-width="3"/>
<line x1="120" y1="95" x2="400" y2="305" stroke="#059669" stroke-width="3" stroke-dasharray="8 5"/>
<circle cx="260" cy="50" r="7" fill="var(--c)"/><circle cx="260" cy="350" r="7" fill="var(--c)"/>
<g font-size="13" font-weight="700" fill="var(--ink)" stroke="var(--card2)" stroke-width="4" stroke-linejoin="round" style="paint-order:stroke">
<text x="260" y="30" text-anchor="middle">Sacral promontory (posterior)</text>
<text x="260" y="380" text-anchor="middle">Symphysis pubis (anterior)</text>
<text x="270" y="130" fill="#DB2777">AP – true conjugate 11 cm</text>
<text x="70" y="190" fill="#2563EB">Transverse 13 cm (widest)</text>
<text x="330" y="280" fill="#059669">Oblique 12 cm</text>
<text x="40" y="235" font-weight="400" fill="var(--ink2)">Iliopectineal line</text>
</g></svg>` },

  menstrual_cycle: { cap: 'Menstrual cycle – hormones, ovary and endometrium over 28 days', svg: `
<svg style="paint-order:stroke" viewBox="0 0 640 420" role="img" aria-label="Menstrual cycle hormone graph">
<line x1="60" y1="250" x2="610" y2="250" stroke="var(--ink2)" stroke-width="1.5"/>
<g font-size="11" fill="var(--ink2)" text-anchor="middle"><text x="60" y="266">Day 1</text><text x="190" y="266">7</text><text x="335" y="266">14</text><text x="475" y="266">21</text><text x="605" y="266">28</text></g>
<path d="M60 200 C150 190 250 175 320 60 C330 40 345 40 355 70 C380 190 450 215 610 210" fill="none" stroke="#2563EB" stroke-width="3"/>
<path d="M60 215 C200 200 250 150 300 110 C330 90 350 170 420 160 C500 140 560 190 610 215" fill="none" stroke="#DB2777" stroke-width="3"/>
<path d="M60 235 C300 235 340 230 360 210 C430 100 500 100 560 200 C580 230 600 235 610 235" fill="none" stroke="#059669" stroke-width="3"/>
<g font-size="12" font-weight="800"><text x="360" y="55" fill="#2563EB">LH surge → ovulation</text><text x="430" y="150" fill="#DB2777">Oestrogen</text><text x="470" y="95" fill="#059669">Progesterone</text><text x="80" y="190" fill="#2563EB">FSH / LH</text></g>
<rect x="60" y="290" width="90" height="34" rx="6" fill="#FCA5A5"/><rect x="150" y="290" width="185" height="34" rx="6" fill="#FDE68A"/><rect x="335" y="290" width="275" height="34" rx="6" fill="#A7F3D0"/>
<g font-size="12" font-weight="800" fill="#1D1A2C" text-anchor="middle"><text x="105" y="312">Menstrual</text><text x="242" y="312">Proliferative</text><text x="472" y="312">Secretory (luteal)</text></g>
<rect x="60" y="335" width="275" height="30" rx="6" fill="var(--nr-soft)"/><rect x="335" y="335" width="275" height="30" rx="6" fill="var(--obg-soft)"/>
<g font-size="12" font-weight="700" fill="var(--ink)" text-anchor="middle"><text x="197" y="355">Ovary: follicular phase</text><text x="472" y="355">Ovary: corpus luteum</text></g>
<text x="20" y="312" font-size="11" fill="var(--ink2)">Uterus</text><text x="20" y="355" font-size="11" fill="var(--ink2)">Ovary</text>
<line x1="335" y1="40" x2="335" y2="370" stroke="var(--ink2)" stroke-dasharray="4 4"/><text x="335" y="395" text-anchor="middle" font-size="12" font-weight="800" fill="var(--ink)">Ovulation ≈ day 14</text>
</svg>` },

  partograph: { cap: 'Partograph – cervicograph with alert and action lines (WHO modified)', svg: `
<svg style="paint-order:stroke" viewBox="0 0 600 400" role="img" aria-label="Partograph cervicograph">
<g stroke="var(--line)" stroke-width="1">${Array.from({length:13},(_,i)=>`<line x1="${70+i*40}" y1="40" x2="${70+i*40}" y2="340"/>`).join('')}${Array.from({length:11},(_,i)=>`<line x1="70" y1="${40+i*30}" x2="550" y2="${40+i*30}"/>`).join('')}</g>
<rect x="70" y="40" width="480" height="300" fill="none" stroke="var(--ink2)" stroke-width="1.5"/>
<g font-size="11" fill="var(--ink2)" text-anchor="end">${Array.from({length:11},(_,i)=>`<text x="62" y="${344-i*30}">${i}</text>`).join('')}</g>
<g font-size="11" fill="var(--ink2)" text-anchor="middle">${Array.from({length:13},(_,i)=>`<text x="${70+i*40}" y="358">${i}</text>`).join('')}</g>
<line x1="70" y1="220" x2="310" y2="40" stroke="#16A34A" stroke-width="3"/><line x1="230" y1="220" x2="470" y2="40" stroke="#DC2626" stroke-width="3"/>
<g fill="#7C3AED"><text x="110" y="226" font-size="18" font-weight="900">X</text><text x="150" y="196" font-size="18" font-weight="900">X</text><text x="230" y="146" font-size="18" font-weight="900">X</text><text x="295" y="76" font-size="18" font-weight="900">X</text></g>
<g font-size="12.5" font-weight="800" stroke="var(--card2)" stroke-width="4" style="paint-order:stroke"><text x="98" y="190" fill="#16A34A" transform="rotate(-37 98 190)">ALERT line (1 cm/hr from 4 cm)</text><text x="290" y="200" fill="#DC2626" transform="rotate(-37 290 200)">ACTION line (4 hr to right)</text></g>
<text x="18" y="190" font-size="12" fill="var(--ink)" font-weight="700" transform="rotate(-90 18 190)">Cervical dilatation (cm)</text>
<text x="310" y="385" font-size="12" fill="var(--ink)" font-weight="700" text-anchor="middle">Hours in active labour</text>
<text x="90" y="250" font-size="11" fill="var(--ink2)">Active phase starts at 4 cm</text>
</svg>` },

  normal_curve: { cap: 'Normal probability curve – area under mean ± 1, 2, 3 SD', svg: `
<svg style="paint-order:stroke" viewBox="0 0 600 330" role="img" aria-label="Normal distribution curve">
<path d="M40 280 C140 278 200 250 240 160 C270 80 290 40 300 40 C310 40 330 80 360 160 C400 250 460 278 560 280" fill="var(--cs)" stroke="var(--c)" stroke-width="3"/>
<line x1="40" y1="280" x2="560" y2="280" stroke="var(--ink2)"/>
<g stroke="var(--ink2)" stroke-dasharray="4 4">${[-3,-2,-1,0,1,2,3].map(k=>`<line x1="${300+k*75}" y1="40" x2="${300+k*75}" y2="285"/>`).join('')}</g>
<g font-size="12" fill="var(--ink)" text-anchor="middle" font-weight="700">${[-3,-2,-1,0,1,2,3].map(k=>`<text x="${300+k*75}" y="300">${k===0?'Mean':(k>0?'+':'–')+Math.abs(k)+' SD'}</text>`).join('')}</g>
<g font-size="12.5" font-weight="800" text-anchor="middle"><text x="300" y="200" fill="#7C3AED">68.27%</text><text x="300" y="232" fill="#DB2777">95.45% (±2 SD)</text><text x="300" y="262" fill="#059669">99.73% (±3 SD)</text></g>
<text x="300" y="322" font-size="12" text-anchor="middle" fill="var(--ink2)">Symmetrical, bell-shaped · mean = median = mode · total area = 1</text>
</svg>` },

  health_pyramid: { cap: 'Three-tier rural health care with population norms (plain / hilly-tribal)', svg: `
<svg style="paint-order:stroke" viewBox="0 0 600 380" role="img" aria-label="Health care delivery pyramid">
<polygon points="300,20 560,350 40,350" fill="var(--cs)" stroke="var(--c)" stroke-width="3"/>
<g stroke="var(--c)" stroke-width="2"><line x1="235" y1="102" x2="365" y2="102"/><line x1="183" y1="168" x2="417" y2="168"/><line x1="131" y1="234" x2="469" y2="234"/><line x1="83" y1="295" x2="517" y2="295"/></g>
<g font-size="12.5" font-weight="800" fill="var(--ink)" text-anchor="middle">
<text x="300" y="70">Tertiary</text><text x="300" y="86" font-weight="500" font-size="11">Medical colleges</text>
<text x="300" y="132">District hospital</text><text x="300" y="150" font-weight="500" font-size="11">Secondary care</text>
<text x="300" y="198">CHC (FRU, 30 beds)</text><text x="300" y="216" font-weight="500" font-size="11">1,20,000 / 80,000</text>
<text x="300" y="260">PHC (MO, 6 beds)</text><text x="300" y="278" font-weight="500" font-size="11">30,000 / 20,000</text>
<text x="300" y="318">Sub-centre / HWC – 5,000 / 3,000</text>
<text x="300" y="340" font-weight="500" font-size="11">Village: ASHA 1 per 1,000 · AWW · VHSNC</text>
</g></svg>` }
};

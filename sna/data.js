/* SNA – Student Nurses App · link catalogue
 * Every URL below was extracted from https://studentnursesapp.my.canva.site/home, /explore, /library, /formats
 * and https://bscnursing.my.canva.site/tools on 17 Dec 2026. Links marked `fixed` were broken or pointed to the
 * wrong file on the Canva site; `was` keeps the original value for the link report.
 */
window.SNA_DATA = (function () {
  const D = 'https://drive.google.com/';
  const f = id => D + 'file/d/' + id + '/view?usp=drivesdk';
  const fl = id => D + 'drive/folders/' + id;

  const canva = {
    home: 'https://studentnursesapp.my.canva.site/home',
    explore: 'https://studentnursesapp.my.canva.site/explore',
    library: 'https://studentnursesapp.my.canva.site/library',
    formats: 'https://studentnursesapp.my.canva.site/formats',
    tools: 'https://bscnursing.my.canva.site/tools',
    admin: 'https://bscnursing.my.canva.site/admin'
  };

  /* ---------- Apps, tools and links used across the app ---------- */
  const links = [
    { id: 'syllabus', title: 'Syllabus', sub: 'Syllabus folder on Google Drive', url: D + 'drive/folders/19tvFTgpcvPImHk3TJUrJ4dIyrFSopLnb?usp=drive_link', icon: 'school' },
    { id: 'upload-ppt', title: 'Upload Students PPT', sub: 'Shared Google Drive folder – add your presentation', url: fl('1-0ainysh3jWrzK4587IQ7khByW4YE8XT'), icon: 'upload', external: true },
    { id: 'app-syllabrix', title: 'Syllabrix', sub: 'Advanced Syllabus Management System', tag: 'Focus. Plan. Achieve.', url: 'https://vsemsyllabus.github.io', frame: true, icon: 'list', color: '#f5c518', cat: 'app' },
    { id: 'app-rostedge', title: 'Rostedge', sub: 'All-in-One Roster, Attendance & Ledger Manager', tag: 'Organize. Track. Simplify.', url: 'https://rostedgepro.github.io', frame: true, icon: 'event', color: '#ff8a3d', cat: 'app' },
    { id: 'app-digiroster', title: 'Clinical Digi Roster', sub: 'Clinical Rotation & Requirement Tracker', tag: 'Simplify Clinical Life.', url: 'https://clinicaldigiroster.github.io', frame: true, icon: 'medical', color: '#9be15d', cat: 'app' },
    { id: 'app-classroom', title: 'Google Classroom', sub: 'Class stream, assignments and announcements', url: 'https://classroom.google.com', icon: 'groups', color: '#34a853', cat: 'app', external: true },
    { id: 'tool-clinicaide', title: 'Clinicaide', sub: 'An all-in-one resource for clinical calculations, conversions and formulas tailored for nursing students.', url: 'https://clinicaide.github.io', frame: true, icon: 'calc', cat: 'clinical' },
    { id: 'tool-labref', title: 'LabRef Pro', sub: 'A complete, searchable guide to clinical lab tests, reference intervals and etiologies for student nurses.', url: 'https://labrefpro.github.io', frame: true, icon: 'science', cat: 'clinical' },
    { id: 'ai-slidesgo', title: 'Slides Go', sub: 'AI Presentation Maker – create engaging presentations faster', url: 'https://slidesgo.com/ai-presentations', icon: 'spark', cat: 'ai', external: true },
    { id: 'ai-slidesdl', title: 'Slides Downloader', sub: 'Slideshare downloader – free PPT/PDF presentations', url: 'https://www.slidesdownloader.com', icon: 'download', cat: 'ai', external: true },
    { id: 'ai-chatgpt', title: 'ChatGPT', sub: 'Generative AI chatbot – get answers and be more productive', url: 'https://chatgpt.com', icon: 'spark', cat: 'ai', external: true },
    { id: 'ai-gemini', title: 'Gemini', sub: "Google's AI model – help with writing, planning and learning", url: 'https://gemini.google.com/app', icon: 'spark', cat: 'ai', external: true },
    { id: 'ai-copilot', title: 'Copilot', sub: 'Generative AI chatbot – advice, feedback and straight answers', url: 'https://copilot.microsoft.com', icon: 'spark', cat: 'ai', external: true },
    { id: 'ex-30day', title: '30-Day Exam Mission Plan', sub: 'Day-wise previous-question schedule, progress tracker and exam timetable', url: 'https://studentnursesapp.github.io', frame: true, icon: 'trophy', cat: 'exam' },
    { id: 'ex-aiims', title: 'AIIMS Exams portal', sub: 'Official notices for NORCET and other AIIMS nursing exams', url: 'https://www.aiimsexams.ac.in', icon: 'trophy', cat: 'exam', external: true },
    { id: 'ex-inc', title: 'Indian Nursing Council', sub: 'INC syllabus, circulars and regulations', url: 'https://www.indiannursingcouncil.org', icon: 'school', cat: 'exam', external: true },
    { id: 'jr-pubmed', title: 'PubMed', sub: 'Search biomedical and nursing research articles', url: 'https://pubmed.ncbi.nlm.nih.gov', icon: 'article', cat: 'journal', external: true },
    { id: 'jr-scholar', title: 'Google Scholar', sub: 'Find journal references for assignments and seminars', url: 'https://scholar.google.com', icon: 'article', cat: 'journal', external: true },
    { id: 'jr-doaj', title: 'DOAJ', sub: 'Directory of Open Access Journals – free full-text journals', url: 'https://doaj.org', icon: 'article', cat: 'journal', external: true },
    { id: 'jr-tnai', title: 'TNAI', sub: 'Trained Nurses Association of India – Nursing Journal of India', url: 'https://tnaionline.org', icon: 'article', cat: 'journal', external: true },
    { id: 'canva-admin', title: 'Admin', sub: 'Admin page of the original Canva site', url: canva.admin, icon: 'settings', external: true },
    { id: 'canva-home', title: 'Original Canva site', sub: 'studentnursesapp.my.canva.site', url: canva.home, icon: 'link', external: true }
  ];

  /* ---------- Evaluation forms (view + direct download) ---------- */
  const form = (id, title, gid, extra) => Object.assign({ id, title, sub: 'Evaluation Form', url: D + 'file/d/' + gid + '/view?usp=drive_link', dl: D + 'uc?export=download&id=' + gid }, extra || {});
  const pending = (id, title, extra) => Object.assign({ id, title, sub: 'Evaluation Form', pending: true }, extra || {});
  const OBG_FOLDER = fl('14ZMDlaf8Y0Xu5z94ebJO20R50lhwWPmm');
  const forms = {
    General: [
      form('f-assignment', 'Assignment', '1KXDzivbiOmN8-z8WIEBNkaMH47ID1MDy'),
      form('f-microteaching', 'Microteaching', '1YlQ3iHwM7CzUhGWifB_O42pJ2fhIrYRR'),
      form('f-healthedu', 'Health Education', '14JNIZur7QPlOPWkDQiSutEAlypgaAHdt'),
      form('f-groupproject', 'Group Project', '14PudQVB9A4Iji1Z8D1THv4ckYY7mkph7'),
      form('f-drugpres', 'Drug Presentation', '1L7s9pVrxfFuyLmq7S_uhhxUAYpdZ7v7I')
    ],
    AHN: [
      form('f-ahn-case', 'Case Study', '14KgIUW-0cLO7UO1NTmM0AUqkHvBQx2aL'),
      form('f-ahn-clinpres', 'Clinical Presentation', '14JaXm14QF0aXPuETXRJJ6sITI0ubz6rv')
    ],
    CHN: [
      pending('f-chn-case', 'Case Study'),
      pending('f-chn-clinexp', 'Clinical Experience'),
      pending('f-chn-nutrition', 'Nutritional Assessment & Demonstration'),
      pending('f-chn-bag', 'Return Demonstration for Bag Technique')
    ],
    MHN: [
      pending('f-mhn-history', 'History Collection'),
      pending('f-mhn-mse', 'Mental Status Examination'),
      pending('f-mhn-case', 'Case Study'),
      pending('f-mhn-psychoedu', 'Psycho Education'),
      pending('f-mhn-process', 'Process Recording'),
      pending('f-mhn-ncw', 'Nursing Care Work')
    ],
    OBG: [
      pending('f-obg-an-case', 'Antenatal – Case Study', { folder: OBG_FOLDER }),
      pending('f-obg-an-care', 'Antenatal – Care Presentation', { folder: OBG_FOLDER }),
      pending('f-obg-pn-case', 'Postnatal – Case Study', { folder: OBG_FOLDER }),
      pending('f-obg-pn-care', 'Postnatal – Care Presentation', { folder: OBG_FOLDER }),
      pending('f-obg-nb-case', 'Newborn – Case Study', { folder: OBG_FOLDER }),
      pending('f-obg-nb-care', 'Newborn – Care Presentation', { folder: OBG_FOLDER })
    ]
  };
  const formNames = { General: 'Common forms', AHN: 'Adult Health Nursing', CHN: 'Community Health Nursing', MHN: 'Mental Health Nursing', OBG: 'Obstetrics & Gynaecological Nursing' };

  /* ---------- Library ---------- */
  const quick = [
    { id: 'lib-fullsyllabus', title: 'Full Syllabus', url: D + 'file/d/1WRGX5L_3wMO6W5XAudVjBKU78RgpC33E/view?usp=sharing', icon: 'description' },
    { id: 'lib-drugbook', title: 'Drug Book', url: fl('1-xSSafsf4bIzc9nxE_mTXkBh3VCrceJq'), icon: 'medical' },
    { id: 'lib-procedures', title: 'Clinical Procedures', url: fl('1LaLw4cQv487-yqwDjCGPBBWoacjHxu5n'), icon: 'list' },
    { id: 'lib-dictionary', title: 'Dictionary', url: fl('1XRm2PjxUMdP6jCe5r-MQRPWbVKzJA03R'), icon: 'book' },
    { id: 'lib-careplan', title: 'Care Plan', url: fl('109G7uEzVL74bYGu2YwfVX_6Ald4xqo3K'), icon: 'edit' }
  ];
  const forYou = [
    { id: 'fy-aging', title: 'Aging, Spirituality and Palliative Care', author: 'Elizabeth MacKinlay', badge: 'searchable', url: D + 'file/d/11soDuG6V482V2X8-wW8bnLw_9FTL-41g/view?usp=drive_link' },
    { id: 'fy-procedures', title: 'Clinical Nursing Procedures', author: 'Annamma Jacob', badge: 'searchable', url: D + 'file/d/1e7dfgF-oDKdlUB6aWoIyVf7oNf1Lt3fS/view?usp=drive_link' },
    { id: 'fy-careplan', title: 'Now Writing Care Plan More Easy', author: 'Guide', badge: 'searchable', url: D + 'file/d/1st0YujTyHOOZ1ySLQ8ws9HN1wkKHzhWN/view?usp=drive_link' }
  ];

  // Semester 3 shelves
  const shelves = [
    {
      id: 'ahn1', sem: 3, title: 'Adult Health Nursing I', short: 'AHN I', seeAll: fl('1-eHfEP7aUqQdF8rCL8LkeOV6zM28oVVC'),
      items: [
        { id: 'ahn1-bundle', title: 'B.Sc. Nursing III Semester: AHN-I', author: 'Dr. B. Venkatesan', pub: 'EMMESS Medical Publishers', cover: 'AHN I', badge: 'xerox', bundle: true, url: fl('1ilipORYVHsFuJ4zsjX6BG6kXUPz_4M5w') },
        { id: 'ahn1-cbs', title: 'Textbook of Adult Health Nursing', author: 'CBS Publishers', badge: 'xerox', url: f('1eNNyOQ7-lxJoqvLdmIjE1Dm4C94tsf7l') },
        { id: 'ahn1-fullunits', title: 'AHN – Full Units Correct Format', author: 'Xerox', badge: 'xerox', url: f('1zsnOSyuZsFZAlXbWb1CVJfzeWBPkkrwi') },
        { id: 'ahn1-msn', title: 'MSN – Full Units Correct Format', author: 'JINC Jodhpur', badge: 'xerox', url: f('1-LBSm_eOvPCcglf--jT21nKjHkSiEoTi') },
        { id: 'ahn1-examformat', title: 'According to Exam Writing Format', author: 'Xerox', badge: 'xerox', url: f('1nkm0jT94WIFalWikpkUCwhoyY0KXEfln') }
      ]
    },
    {
      id: 'pharm1', sem: 3, title: 'Pharmacology I', short: 'Pharmacology', seeAll: fl('104xKV6swJjICc-pnEt0GQ69fBHpxB03g'),
      items: [
        { id: 'pharm1-bundle', title: 'Pharmacology Full Units Syllabus Wise', author: 'Xerox', cover: 'PHARMA.', badge: 'xerox', bundle: true, url: fl('1hoMacYJCUUwZjJpxpOdYG1njVUhQSZ8i'), fixed: 'The title text linked to the AHN textbook file instead of the Pharmacology unit bundle folder.', was: f('1eNNyOQ7-lxJoqvLdmIjE1Dm4C94tsf7l') },
        { id: 'pharm1-panwar', title: 'Essentials of Pharmacology for Nurses – Correct Format for Exam', author: 'P.K. Panwar', pub: 'AITBS Publishers', badge: 'xerox', url: f('1kiqGwRPLKdErGOyhha4A1_3-oc5BVDE8') },
        { id: 'pharm1-kdt', title: 'Essentials of Medical Pharmacology', author: 'K.D. Tripathi', pub: 'Jaypee', badge: 'searchable', url: f('1kyYy6PErhEIy2X559zSkw6tZcq6Y2Sft') },
        { id: 'pharm1-sugandha', title: 'Textbook of Pharmacology and Pathology-I – According to Syllabus', author: 'Dr. Sugandha', pub: 'Lotus Publishers', badge: 'xerox', url: f('1vXn-Sm7dSAPIL8kCM0cnmMwAfOpMgdDN') },
        { id: 'pharm1-karch', title: 'Focus on Nursing Pharmacology', author: 'Amy M. Karch', pub: 'Wolters Kluwer', badge: 'searchable', url: f('11Laeh3hh1qf-JLasJ50XYeTTMGEmn7e6') }
      ]
    },
    {
      id: 'path1', sem: 3, title: 'Pathology I', short: 'Pathology', seeAll: fl('1C1ZYIWfTNhj7Vih6EbaxUVy9ZC_gZze0'),
      items: [
        { id: 'path1-bundle', title: 'Pathology Full Units Syllabus Wise', author: 'Prof. (Dr.) M. Kavimani · Xerox', cover: 'PATH I', badge: 'xerox', bundle: true, url: fl('1jRFIkmYLnG08gX1DXNHAt9pWQaIPVgsE'), fixed: 'The title text linked to the AHN textbook file instead of the Pathology unit bundle folder.', was: f('1eNNyOQ7-lxJoqvLdmIjE1Dm4C94tsf7l') },
        { id: 'path1-swami', title: 'Pathology & Genetics for Nurses', author: 'K. Swaminathan', pub: 'Jaypee', badge: 'xerox', url: f('1e9OY--FZuYpC40Y42iTK3Lc_ZIDtMzkS') },
        { id: 'path1-harsh', title: 'Textbook of Pathology', author: 'Harsh Mohan', pub: 'Jaypee', badge: 'searchable', url: f('1kpe7k9mlUSRfYlZvDrgbCo87i9J_c9QB') },
        { id: 'path1-sugandha', title: 'Pharmacology and Pathology-I – According to Syllabus (from pg. 36)', author: 'Dr. Sugandha', pub: 'Lotus Publishers', badge: 'xerox', url: f('1lflrDJ7rjPyFdY-vantxfBhZNkndgXmE') },
        { id: 'path1-nayak', title: 'Exam Preparatory Manual for Undergraduates – Pathology', author: 'Ramdas Nayak', pub: 'Jaypee', badge: 'searchable', url: f('1C75U2UKl8_t4YvbEcfFXRfhjmgnOxYH5') }
      ]
    },
    {
      id: 'micro', sem: 3, title: 'Microbiology', short: 'Microbiology', seeAll: fl('1A4MHKpMOEtJKT_gIxZL4p1im1XGrCLRO'),
      items: [
        { id: 'micro-bundle', title: 'Applied Microbiology Syllabus Wise', author: 'Xerox', cover: 'MICR.', badge: 'xerox', bundle: true, url: fl('1hqp6ECW0bCdZB9bpPjV5EvEU8MULsvjc') },
        { id: 'micro-gupte', title: 'The Short Textbook of Medical Microbiology for Nurses', author: 'Satish Gupte', badge: 'xerox', url: f('1-ZEMUbVHAO-85LbgJMkv88btoUREf58h') },
        { id: 'micro-ananth', title: 'Textbook of Microbiology', author: 'Ananthanarayan & Paniker', badge: 'xerox', url: f('1Ub2WhQlxUJaK_w91smt9Ufnc96dTtNYc') },
        { id: 'micro-notes', title: 'Microbiology Notes (handwritten)', author: 'Xerox', badge: 'xerox', url: f('1hWWqqgoY1U8ZxEoEPxF4xMu-Lw3gq3iv') },
        { id: 'micro-sastry', title: 'Review of Microbiology & Immunology – Exam Preparation Edition', author: 'Apurba Sankar Sastry', badge: 'searchable', url: f('1PfkYrl9HEumhkkAIKihtf4bp-4MT0n4j') }
      ]
    },
    {
      id: 'icps', sem: 3, title: 'Infection Control and Patient Safety', short: 'Infection Control', seeAll: fl('1Cw3DWyILrmS103fmBkU9z009UqkS_E4e'),
      items: [
        { id: 'icps-bundle', title: 'Infection Control and Patient Safety', author: 'Xerox', cover: 'INFEC. CNTRL & PT SAFETY', badge: 'xerox', bundle: true, url: fl('1hwzn6_sh7O4GkRbmuhkMxLVn4os0-yjb'), fixed: 'The folder link had "%20in" stuck to the end, so Google Drive could not open it.', was: fl('1hwzn6_sh7O4GkRbmuhkMxLVn4os0-yjb%20in') },
        { id: 'icps-wani', title: 'A Textbook of Infection Control & Safety – According to Syllabus', author: 'Dr. Imtiyaz Wani', badge: 'xerox', url: f('1kapk41Ht6V4TpH-Boob1V8HMFfxIaWjF') },
        { id: 'icps-cbs', title: 'Textbook of Applied Microbiology – Unit 7, 8, 9 Infection Control and Safety', author: 'CBS Publication', badge: 'xerox', url: f('1oNuwqlDi-ANkUP4XxBEWqeUdbN0AYpOt') }
      ]
    }
  ];

  // Subjects per semester. `shelf` opens a shelf, `url` opens a Drive folder/file, nothing = not uploaded yet.
  const sems = {
    1: [{ t: 'Applied Anatomy' }, { t: 'Applied Physiology' }, { t: 'Applied Sociology' }, { t: 'Applied Psychology' }, { t: 'Communicative English' }, { t: 'Nursing Foundations I' }],
    2: [{ t: 'Applied Biochemistry' }, { t: 'Nutrition & Dietetics' }, { t: 'Nursing Foundations II' }, { t: 'Health/Nursing Informatics & Technology' }],
    3: [{ t: 'AHN I', shelf: 'ahn1' }, { t: 'Pharmacology I', shelf: 'pharm1' }, { t: 'Pathology I', shelf: 'path1' }, { t: 'Microbiology', shelf: 'micro' }, { t: 'Infection Control Including Safety', shelf: 'icps' }],
    4: [
      { t: 'AHN II', id: 'sem4-ahn2', url: D + 'drive/folders/1DrMgvsRhedwrNnI0t1hXvgodeY3W5OD3?usp=drive_link' },
      { t: 'Pharmacology II', id: 'sem4-pharm', url: fl('1mYdDw7qOyP6AYngX-BB4TQWgNliwcJOH') },
      { t: 'Pathology II', id: 'sem4-path', url: fl('1tGPyUWksagvT-7uJx13Qj6KPFGZjzdbR') },
      { t: 'Genetics', id: 'sem4-genetics', url: D + 'drive/folders/1Gj7zOoa-NgEURXhPDz5XafONdnORQcDn?usp=drive_link' },
      { t: 'Professionalism', id: 'sem4-prof', url: D + 'drive/folders/1xJEOK724PaQfV-Jndp4IwFmgZ5ltQz-r?usp=drive_link' },
      { t: 'Human Values', id: 'sem4-values', url: D + 'drive/folders/1AJmsq7_jIqLKBXPFeU1U8nKk7SLQZt5X?usp=drive_link' },
      { t: 'Palliative Care Module', id: 'sem4-palliative', url: D + 'file/d/1cNui25jn4TcDPBe6NAQ0WeJT_W3Z_HuV/view?usp=drivesdk' }
    ],
    5: [{ t: 'Child Health Nursing I' }, { t: 'Mental Health Nursing I' }, { t: 'Community Health Nursing I' }, { t: 'Educational Technology/Nursing Education' }, { t: 'Introduction to Forensic Nursing and Indian Laws' }],
    6: [{ t: 'Child Health Nursing II' }, { t: 'Mental Health Nursing II' }, { t: 'Nursing Management & Leadership' }, { t: 'Midwifery/Obstetrics & Gynaecology I' }],
    7: [{ t: 'Community Health Nursing II' }, { t: 'Nursing Research and Statistics' }, { t: 'Midwifery/Obstetrics & Gynaecology II' }],
    8: [{ t: 'Internship (Intensive Practicum)' }]
  };

  /* ---------- Formats page ---------- */
  const faculty = [
    ['Mrs. Packialakshmi K', 'Assistant Professor'], ['Mrs. Girija R', 'Assistant Professor'],
    ['Mrs. Punitha K R', 'Assistant Professor'], ['Mr. Ebin Samuel J', 'Associate Professor'],
    ['Mrs. Mahalakshmi M', 'Nursing Tutor'], ['Ms. Pavithra K', 'Nursing Tutor'],
    ['Mrs. Gayathri P', 'M.Sc Nursing Tutor'], ['Mrs. Vimalarani R', 'Nursing Tutor'],
    ['Ms. Janani Shivaji S', 'M.Sc Nursing Tutor'], ['Mrs. Ruth Saranya', 'Associate Professor']
  ];
  const examFormats = {
    AHN: { title: 'AHN – Disease Condition Format', items: ['Introduction', 'Definition', 'Incidence', 'Etiology', 'Risk Factors', 'Pathophysiology', 'Clinical Manifestations', 'Diagnostic Evaluation', 'Medical Management', 'Surgical Management', 'Nutritional Management', 'Nursing Management (Assessment, Diagnosis, Goals, Interventions, Rationale, Implementation, Evaluation)', 'Prevention', 'Conclusion', 'Journal Reference', 'Theory Application'] },
    PHAR: { title: 'Pharmacology – Drug Format', items: ['Introduction', 'Name of the Drug (generic name and brand name)', 'Dose (mg/mcg etc. – adult and paediatric if needed)', 'Route (oral, IV, IM, SC, intranasal etc.)', 'Frequency (OD, BD, TDS etc.)', 'Pharmacodynamics – classification and mechanism of action (flowchart or sentences)', 'Pharmacokinetics – absorption, distribution, metabolism, excretion', 'Indications', 'Contraindications', 'Side effects / adverse effects system-wise (CNS, cardiovascular, respiratory, GIT, renal, skin)', 'Precautions', "Nurse's responsibility – before, during and after administration (monitoring, patient education, documentation)", 'Conclusion – cost of drug, preservation / storage, special policy (schedule drug, narcotic etc.)'] },
    PATH: { title: 'Pathology Format', items: ['Introduction – brief definition or overview (2–3 lines)', 'Types / Classification (if applicable)', 'Etiology (causes) – genetic, infectious, trauma etc.', 'Pathogenesis – sequence of events; a flowchart scores more', 'Morphology – gross and microscopic features', 'Clinical Features – signs and symptoms', 'Laboratory Diagnosis – blood, urine/stool, biopsy/histopathology, imaging', 'Complications – short and long term', 'Prognosis / Treatment Summary', 'Conclusion – importance of diagnosis and prevention (2–3 lines)'] }
  };
  const assignmentPrompt = 'Assignment on ({topic}) including introduction, definitions, content in explained and brief, summary, conclusion - in brief and bibliography from 4 Indian Nursing textbooks including Author Name, Name of the Book, Publisher, Year, Edition, Pg. No.';

  /* ---------- Problems found on the Canva site (shown in the link report) ---------- */
  const issues = [
    { level: 'fixed', text: 'Library › Pharmacology: "Pharmacology Full Units Syllabus Wise" opened the AHN textbook. It now opens the Pharmacology unit bundle folder.' },
    { level: 'fixed', text: 'Library › Pathology: "Pathology Full Units Syllabus Wise" opened the AHN textbook. It now opens the Pathology unit bundle folder.' },
    { level: 'fixed', text: 'Library › Infection Control: the unit bundle folder link ended in "%20in", so Drive showed an error. The extra text is removed.' },
    { level: 'fixed', text: 'Library: hidden overlapping links on the Pharmacology, Pathology, Microbiology and Infection Control shelves pointed at other subjects (AHN bundle, Pharma bundle, AHN exam format). Each card here opens only its own file.' },
    { level: 'fixed', text: 'Library: semester buttons 1, 2, 6, 7 and 8 all jumped to the same place and 5 was not clickable. Every semester now has its own page.' },
    { level: 'warn', text: 'Home › Evaluation forms: every CHN, MHN and OBG form pointed to studentnursesapp.github.io (the 30-day exam plan), not to a form. They are marked "Not uploaded yet" until the files are added; OBG opens its Drive folder.' },
    { level: 'warn', text: 'Explore: Competitive Exam Prep, Podcast, Explanation Videos and Journals had no links. They are now filled with working resources (the podcast is still marked coming soon).' },
    { level: 'warn', text: 'Library: no files are linked yet for Semesters 1, 2, 5, 6, 7 and 8.' },
    { level: 'fixed', text: 'Formats › Pharmacology drug format skipped number 6. The list is renumbered.' },
    { level: 'fixed', text: 'Spelling: Evaluvation → Evaluation, Wriring → Writing, comming → coming, Am M. Karch → Amy M. Karch, Obstetrics11 → Obstetrics, DEMONSTATION → DEMONSTRATION, devolped → developed.' },
    { level: 'fixed', text: 'Home showed two identical "Formats" buttons and a fixed "5 SEM" badge; the semester is now your own setting and is used in the letter generator.' }
  ];

  return { canva, links, forms, formNames, quick, forYou, shelves, sems, faculty, examFormats, assignmentPrompt, issues };
})();

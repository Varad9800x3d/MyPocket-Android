// Stickers stand in for item pictures. All the art is drawn here as SVG, so
// there are no image files. guessSticker() picks one from an item's name.
"use strict";

const STICKERS = {};
{
  const K = "#333a46", G = "#8b95a7", S = "#dbe0ea", B = "#3183e8", A = "#a8d8ff", Rd = "#e5484d", O = "#f5882f", Y = "#ffc53d",
    N = "#33a866", D = "#21794a", T = "#a5693a", H = "#dfa86a", W = "#fff", Pk = "#f472b6", V = "#8b5cf6", Q = "#14b8a6";

  // Shapes on a 48 × 48 square: [element, fill, outline colour, outline width].
  const R = (x, y, w, h, r, fill) => [`rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}"`, fill];
  const C = (x, y, r, fill) => [`circle cx="${x}" cy="${y}" r="${r}"`, fill];
  const E = (x, y, rx, ry, fill, turn) => [`ellipse cx="${x}" cy="${y}" rx="${rx}" ry="${ry}"` + (turn ? ` transform="rotate(${turn} ${x} ${y})"` : ""), fill];
  const P = (d, fill) => [`path d="${d}"`, fill];
  const L = (d, colour, width) => [`path d="${d}"`, "none", colour, width];
  const turned = (degrees, x, y, ...shapes) => shapes.map(([tag, ...paint]) => [`${tag} transform="rotate(${degrees} ${x} ${y})"`, ...paint]);
  const around = (count, x, y, shape) => Array.from({length: count}, (_, i) => turned(i * 360 / count, x, y, shape)[0]);

  let group = "";
  // words are regular-expression choices; put a longer phrase before its own start.
  const add = (id, name, words, ...art) => STICKERS[id] = {group, name, words, art};

  group = "Technology";
  add("phone", "Phone", "smartphone|cellphone|phone|mobile|iphone|redmi|oneplus|pixel|realme|poco|iqoo|vivo|oppo|nokia|galaxy [amsfz]\\d+|moto [ge]\\d*",
    R(13, 3, 22, 42, 5, K), R(15.5, 9, 17, 29, 2, A), R(20, 5, 8, 1.8, .9, G), C(24, 41.6, 1.8, S));
  add("laptop", "Laptop", "laptop|macbook|chromebook|thinkpad|ideapad|vivobook|zenbook|inspiron|pavilion",
    R(8, 8, 32, 24, 3, K), R(11, 11, 26, 18, 1, A), P("M3 33h42l-3 6H6z", S), R(19, 33, 10, 2.2, 1, G));
  add("tablet", "Tablet", "galaxy tab|tablet|ipad|kindle",
    R(8, 4, 32, 40, 4, K), R(11, 8, 26, 31, 1, A), C(24, 41.5, 1.5, S));
  add("monitor", "TV or monitor", "television|monitor|desktop|computer|imac|tv|pc",
    R(3, 7, 42, 29, 3, K), R(6, 10, 36, 23, 1, A), P("M8 31l10-11 7 7 6-6 9 10z", B), C(35, 15, 3, Y), P("M20 36h8l2 6H18z", G), R(13, 41, 22, 3.5, 1.7, K));
  add("keyboard", "Keyboard", "keyboard",
    R(3, 13, 42, 23, 4, S), ...[7, 13.2, 19.4, 25.6, 31.8, 37].flatMap(x => [R(x, 17, 4, 4, 1, K), R(x, 23, 4, 4, 1, K)]),
    R(7, 29.5, 5, 3.5, 1, K), R(14, 29.5, 20, 3.5, 1, K), R(36, 29.5, 5, 3.5, 1, K));
  add("mouse", "Mouse", "mouse",
    P("M12 20C12 11 17 5 24 5s12 6 12 15v9c0 9-5 14-12 14s-12-5-12-14z", S), L("M24 5v16M12 22h24", G, 2), R(21.8, 10, 4.4, 9, 2.2, B));
  add("headphones", "Headphones", "airpods max|headphone|headset|wh 1000xm\\d|wh ch\\d+\\w*",
    L("M9 30v-7a15 15 0 0 1 30 0v7", K, 4.5), R(12, 28, 5, 13, 2.5, K), R(31, 28, 5, 13, 2.5, K), R(5, 26, 9, 17, 4.5, Rd), R(34, 26, 9, 17, 4.5, Rd));
  add("earbuds", "Earbuds", "earphone|earbud|airpods?|neckband|buds|tws|iem",
    R(12, 17, 6.5, 26, 3.2, S), C(14, 14, 8.5, S), C(12.5, 13, 3.2, K), R(29.5, 17, 6.5, 26, 3.2, S), C(34, 14, 8.5, S), C(35.5, 13, 3.2, K));
  add("speaker", "Speaker", "home theat(?:re|er)|sound ?bar|speaker|echo dot|homepod|alexa",
    R(11, 3, 26, 42, 5, K), C(24, 13, 5, G), C(24, 13, 2, K), C(24, 31, 10, G), C(24, 31, 5.5, B), C(24, 31, 2, K));
  add("watch", "Watch", "smartwatch|fitness band|smart band|mi band|fitbit|watch",
    R(16, 2, 16, 44, 5, G), R(37, 20, 3.5, 8, 1.7, K), R(11, 11, 26, 26, 8, K), R(14, 14, 20, 20, 5, A), L("M24 18v7l5 3", K, 2.6));
  add("camera", "Camera", "camcorder|handycam|polaroid|webcam|camera|dslr|gopro|lens",
    P("M15 11l4-5h10l4 5z", K), R(4, 10, 40, 31, 5, K), R(4, 16, 40, 4, 0, G), C(24, 27, 11, S), C(24, 27, 7.5, B), C(21, 24, 2.3, A), R(35, 12, 6, 3, 1.5, Y));
  add("controller", "Game controller", "controller|gamepad|joystick|dualsense|dualshock|joy ?con",
    P("M13 11h22c6 0 10 8 11 18 1 8-2 11-5 11-4 0-6-6-9-8H16c-3 2-5 8-9 8-3 0-6-3-5-11 1-10 5-18 11-18z", V), L("M14 18v9M9.5 22.5h9", W, 3), C(33, 18.5, 2.5, Y), C(38, 23.5, 2.5, Rd));
  add("console", "Game console", "playstation|nintendo switch|nintendo|steam deck|game ?boy|console|xbox|ps[2345]",
    R(2, 11, 44, 26, 11, Q), R(14, 15, 20, 18, 2, K), R(16, 17, 16, 14, 1, A), L("M8.500 20v8M4.500 24h8", K, 2.800),
    C(40, 21, 2.200, Y), C(40, 28, 2.200, Rd));
  add("drive", "Storage drive", "pen ?drive|flash drive|usb drive|hard (?:disk|drive)|memory card|sd card|micro ?sd|ssd|hdd",
    R(17, 3, 14, 14, 2, S), R(20, 7, 3, 4, .5, K), R(25, 7, 3, 4, .5, K), R(13, 15, 22, 30, 5, B), C(24, 36, 3, A));
  add("charger", "Charger or battery", "power ?bank|charger|adapt[eo]r|battery|batteries|cable",
    R(20, 3, 8, 5, 1.5, G), R(10, 7, 28, 38, 6, K), P("M27 13l-11 15h7l-2 11 11-16h-7z", Y));
  add("router", "Router", "router|modem|wi ?fi|dongle",
    L("M11 29L8 9M37 29l3-20", K, 3.2), L("M19 18a7 7 0 0 1 10 0M15 13a13 13 0 0 1 18 0", B, 2.8), R(4, 27, 40, 14, 4, K), C(12, 34, 2.2, N), C(19, 34, 2.2, N), C(26, 34, 2.2, Y));
  add("printer", "Printer", "printer|scanner",
    R(13, 4, 22, 15, 2, S), R(4, 16, 40, 21, 4, K), C(37, 22, 2.2, N), R(12, 28, 24, 16, 2, S), L("M17 34h14M17 39h10", G, 2.2));
  add("calculator", "Calculator", "calculator|fx 991\\w*",
    R(10, 3, 28, 42, 5, K), R(14, 8, 20, 9, 2, A), ...[21, 28.5, 36].flatMap(y => [14, 21.5, 29].map(x => R(x, y, 5, 5, 1.2, x === 29 && y === 36 ? O : S))));

  group = "Plants and flowers";
  add("rose", "Rose", "rose",
    L("M24 27v18", D, 3.6), E(16, 36, 7, 3.8, N, 28), E(32, 39, 7, 3.8, N, -28), C(24, 17, 13, Rd), L("M15 17c2 9 16 9 18 0M19 14c1 7 10 7 11 0M22 14c0-4 6-4 5 1", "#9f1d22", 2.2));
  add("tulip", "Tulip", "tulip",
    L("M24 26v19", D, 3.6), P("M23 44c-9-1-13-7-13-15 8 1 12 7 13 15z", N), P("M25 44c9-1 13-6 13-13-8 1-12 6-13 13z", D),
    P("M12 6l7 6 5-8 5 8 7-6c2 14-3 22-12 22S10 20 12 6z", Pk));
  add("sunflower", "Sunflower", "sunflower",
    L("M24 30v15", D, 3.6), E(32, 39, 7, 3.6, N, -28), ...around(12, 24, 19, E(24, 9, 3.6, 8, Y)), C(24, 19, 8.5, T), C(24, 19, 4.5, "#70431f"));
  add("flower", "Flower", "flower|dais(?:y|ie)|lil(?:y|ie)|orchid|marigold|jasmine|hibiscus|bouquet|dahlia",
    L("M24 30v15", D, 3.6), E(16, 39, 7, 3.6, N, 28), ...around(7, 24, 19, E(24, 10, 5.2, 8, B)), C(24, 19, 6.5, Y));
  add("lotus", "Lotus", "lotus",
    E(24, 39, 19, 4.5, N), P("M24 38C11 38 4 29 4 21c9 0 16 6 20 17z", Pk), P("M24 38c13 0 20-9 20-17-9 0-16 6-20 17z", Pk),
    P("M24 38C14 34 10 24 13 13c8 5 12 13 11 25z", "#f9a8d4"), P("M24 38c10-4 14-14 11-25-8 5-12 13-11 25z", "#f9a8d4"), P("M24 38c-8-8-9-20 0-31 9 11 8 23 0 31z", Pk));
  add("cactus", "Cactus", "cactus|cacti|succulent|aloe vera|aloe",
    P("M19 34V13a5 5 0 0 1 10 0v21z", N), P("M19 28h-4a7 7 0 0 1-7-7v-4a3 3 0 0 1 6 0v4a1 1 0 0 0 1 1h4z", N),
    P("M29 30h4a7 7 0 0 0 7-7v-3a3 3 0 0 0-6 0v3a1 1 0 0 1-1 1h-4z", N), L("M24 13v17", D, 1.8), C(24, 7, 3.2, Pk), P("M13 34h22l-3 11H16z", O), R(11, 31, 26, 5, 2, "#d26a17"));
  add("plant", "Potted plant", "money plant|snake plant|plant pot|flower ?pot|planter|sapling|plant|fern",
    P("M24 30C12 29 7 21 8 12c10 1 16 7 16 18z", N), P("M24 30c12-1 17-9 16-18-10 1-16 7-16 18z", D), P("M24 29c-8-7-8-17 0-25 8 8 8 18 0 25z", N),
    L("M24 14v17", D, 1.8), P("M13 31h22l-3 14H16z", T), R(11, 28, 26, 6, 2, "#8a5530"));
  add("tree", "Tree or bonsai", "bonsai|tree",
    R(21, 24, 6, 18, 2, T), C(14, 22, 9, D), C(34, 22, 9, D), C(24, 13, 11, N), C(24, 24, 8, N), R(10, 40, 28, 6, 3, "#8a5530"));
  add("leaf", "Leaf or herb", "tulsi|basil|mint|herb|seed|leaf|leaves",
    P("M41 5C18 5 8 17 8 30c0 4 1 7 3 9 17 3 32-9 30-34z", N), L("M6 44c6-14 15-22 25-28M17 29l1-10M24 22h10", D, 2.8));

  group = "Everyday things";
  add("book", "Book", "notebook|textbook|dictionary|magazine|journal|novel|comic|manga|diary|atlas|book",
    P("M9 8a4 4 0 0 1 4-4h26v35H13a4 4 0 0 0-4 4z", Rd), P("M13 38h26v7H13a3.5 3.5 0 0 1 0-7z", S), R(16, 11, 17, 9, 1.5, Y), L("M14 5v31", "#b3262b", 2));
  add("backpack", "Bag", "back ?pack|rucksack|hand ?bag|suitcase|luggage|trolley|duff(?:el|le)|purse|bag",
    L("M18 11V9a6 6 0 0 1 12 0v2", K, 3.2), R(5, 22, 7, 17, 3.5, "#0f8677"), R(36, 22, 7, 17, 3.5, "#0f8677"), R(9, 10, 30, 35, 10, Q),
    R(14, 26, 20, 13, 4, "#0f8677"), L("M16 31h16", S, 2.2), R(16, 15, 16, 4, 2, "#0f8677"));
  add("wallet", "Wallet", "wallet",
    P("M8 14l27-9 4 9z", N), R(4, 12, 40, 31, 5, T), R(27, 21, 19, 12, 4, H), C(33, 27, 2.4, K));
  add("shoe", "Shoe", "foot ?wear|air max|sneaker|sandal|slipper|chappal|jordans?|crocs|boot|heel|shoe",
    P("M5 17h11c2 6 7 11 14 12l9 3c4 1 6 4 6 8H5z", B), R(5, 17, 6, 10, 1, "#1d5cae"), R(4, 36, 42, 7, 3.5, S), L("M20 23l-4 4M25 27l-3 4M31 30l-2 4", W, 2.3));
  add("shirt", "Clothing", "t ?shirt|sweat ?shirt|shirt|hoodie|jacket|sweater|kurta|dress|jersey|blazer|saree|sari|lehenga|coat|tee",
    P("M16 5L4 12l4 11 6-3v24h20V20l6 3 4-11-12-7c-1 4-4 6-8 6s-7-2-8-6z", O), L("M16 5c1 4 4 6 8 6s7-2 8-6", "#b4560a", 2.2));
  add("jeans", "Jeans or trousers", "track ?pant|trouser|jogger|jeans|pant|short",
    P("M12 4h24l4 41H29l-5-27-5 27H8z", B), R(12, 4, 24, 6, 1, "#1d5cae"), L("M24 11v7M15 11c0 4 3 6 6 6M33 11c0 4-3 6-6 6", A, 1.7));
  add("cap", "Cap or hat", "beanie|(?<!bottle )cap|hat",
    P("M8 32c0-12 7-20 16-20s16 8 16 20z", Rd), C(24, 12, 3, "#b3262b"), P("M7 31h28c7 0 11 3 11 8H15c-5 0-8-3-8-8z", "#b3262b"));
  add("glasses", "Glasses", "sun ?glass|spectacle|glasses|goggle|specs",
    C(13, 27, 9, A), C(35, 27, 9, A), L("M4 27a9 9 0 1 0 18 0 9 9 0 1 0-18 0M26 27a9 9 0 1 0 18 0 9 9 0 1 0-18 0M22 25q2-3 4 0M4 25l2-10 6-2M44 25l-2-10-6-2", K, 3.2));
  add("ring", "Jewellery", "jewell?ery|gold chain|silver chain|necklace|bracelet|earring|pendant|bangle|ring",
    L("M24 19a13 13 0 1 1-.1 0z", Y, 5), P("M18 6h12l5 6-11 10-11-10z", A), L("M14 12h20", B, 1.6));
  add("key", "Keys", "key ?chain|key ?ring|key",
    L("M22 22l19 19M33 33l6-6M39 39l5-5", Y, 6), C(16, 16, 12, Y), C(14, 14, 4.5, "#9a6a00"));
  add("helmet", "Helmet", "helmet",
    P("M4 27C4 14 13 7 25 7c11 0 19 8 19 19v9a5 5 0 0 1-5 5H24l-5-4h-8c-5 0-7-4-7-9z", Y), P("M22 17h21l1 11H30a8 8 0 0 1-8-11z", K),
    L("M8 24c2-8 8-12 17-12", W, 3), L("M32 34h7M32 37.500h5", K, 2), C(14, 29, 3.500, "#c98a0c"));
  add("lamp", "Lamp or light", "ring light|night light|flash ?light|lantern|torch|light|lamp|bulb",
    P("M15 4h18l9 21H6z", Y), L("M24 25v16", K, 4), E(24, 42, 13, 4, K), L("M14 30l-3 4M34 30l3 4", Y, 2.6));
  add("chair", "Chair", "bean ?bag|chair|stool",
    R(12, 3, 24, 24, 5, T), R(16, 8, 16, 14, 3, H), L("M13 32v13M35 32v13M19 32v8M29 32v8", T, 4), R(9, 26, 30, 7, 3, H));
  add("sofa", "Sofa", "recliner|settee|couch|sofa",
    L("M9 39v5M39 39v5", K, 3.5), R(8, 9, 32, 22, 6, Q), R(9, 27, 30, 12, 2, "#2fd0bd"), R(2, 21, 11, 20, 5, "#0f8677"), R(35, 21, 11, 20, 5, "#0f8677"));
  add("table", "Table or desk", "table|desk",
    L("M9 19v25M39 19v25", T, 4.5), R(3, 12, 42, 8, 2, H), R(9, 20, 30, 5, 1, T));
  add("bottle", "Bottle", "bottle|flask|thermos|sipper|tumbler",
    P("M19 9h10v5c4 2 6 5 6 9v18a4 4 0 0 1-4 4H17a4 4 0 0 1-4-4V23c0-4 2-7 6-9z", A), R(13, 27, 22, 10, 0, B), R(19, 2, 10, 8, 2, K));
  add("mug", "Mug or cup", "tea ?cup|mug|cup",
    L("M33 20h4a7 7 0 0 1 0 14h-4", Rd, 4.5), P("M8 15h27v22a8 8 0 0 1-8 8H16a8 8 0 0 1-8-8z", Rd), L("M16 9c-3-3 3-4 0-7M26 9c-3-3 3-4 0-7", G, 2.6));
  add("pot", "Kitchen item", "pressure cooker|air fryer|microwave|induction|utensil|grinder|blender|toaster|kettle|cooker|mixer|kadai|tawa|oven|pot|pan",
    L("M9 23H3M39 23h6", K, 4), P("M8 19h32v18a8 8 0 0 1-8 8H16a8 8 0 0 1-8-8z", G), R(20, 7, 8, 8, 3, K), R(6, 13, 36, 7, 3.5, K), L("M14 27v10", S, 3));
  add("fridge", "Fridge", "refrigerator|freezer|fridge",
    R(15, 42, 4, 4, 1, K), R(29, 42, 4, 4, 1, K), R(11, 2, 26, 42, 4, S), L("M11 17h26", G, 2.2), R(15, 6, 3.2, 7, 1.6, K), R(15, 22, 3.2, 12, 1.6, K));
  add("washer", "Washing machine", "washing machine|dish ?washer|washer",
    R(8, 3, 32, 42, 4, S), L("M8 14h32", G, 2), C(14, 9, 2.2, K), R(23, 6.5, 12, 4.5, 1, B), C(24, 29, 12, G), C(24, 29, 8, A), L("M18 30q3-3 6 0t6 0", B, 2.4));
  add("clock", "Clock", "clock|alarm",
    L("M10 9l-5 5M38 9l5 5", K, 4.5), L("M14 40l-4 5M34 40l4 5", K, 3.8), C(24, 26, 18, Rd), C(24, 26, 14, S), L("M24 17v9l7 5", K, 3));
  add("fan", "Fan or cooler", "cooler|fan",
    L("M24 35v8", K, 4.5), E(24, 43.5, 13, 3, K), C(24, 20, 17, S), ...around(3, 24, 20, P("M24 20c-3-6-1-13 5-13s5 10-5 13z", B)), C(24, 20, 4, K));
  add("umbrella", "Umbrella", "umbrella|rain ?coat",
    L("M24 2v4M24 26v14a4.5 4.5 0 0 1-9 0", K, 3.2), P("M3 26C4 13 13 5 24 5s20 8 21 21c-4-3-10-3-14 0-4-3-10-3-14 0-4-3-10-3-14 0z", V));
  add("pen", "Pens and pencils", "stationery|sketch ?pen|pencil|marker|crayon|pen",
    P("M32 6l10 10-23 23-10-10z", B), P("M9 29l10 10-15 5z", H), P("M5.5 39.5l3 3-4.500 1.500z", K), P("M32 6l4-4a3 3 0 0 1 4 0l6 6a3 3 0 0 1 0 4l-4 4z", K), L("M16 29l18-18", A, 2.2));
  add("ball", "Ball", "basketball|volleyball|football|soccer|ball",
    C(24, 24, 20, S), P("M24 15l9 6.5-3.500 10.500h-11L15 21.500z", K), L("M24 15V5M33 21.500l10-3M29.500 32l6 9M18.500 32l-6 9M15 21.500l-10-3", K, 2.3));
  add("bat", "Cricket bat", "cricket (?:bat|kit)|cricket|bat",
    ...turned(38, 22, 24, R(19, 0, 6, 15, 3, K), P("M17 14h10l2 5v25a3 3 0 0 1-3 3h-8a3 3 0 0 1-3-3V19z", H), L("M22 21v21", "#b37a3c", 1.8)), C(39, 39, 6.5, Rd));
  add("racket", "Racket", "shuttlecock|badminton|racquet|racket|tennis",
    ...turned(35, 24, 24, R(21, 35, 6, 13, 2.5, K), L("M24 29v8", Rd, 4), E(24, 15, 12, 14, "#eef2f8"),
      L("M18 4v22M24 2v26M30 4v22M13 9h22M12 15h24M13 21h22", G, 1), L("M24 1a12 14 0 1 1-.1 0z", Rd, 3.8)));
  add("dumbbell", "Gym weights", "kettle ?bell|dumbbell|barbell|weight|gym",
    ...turned(-30, 24, 24, R(15, 21, 18, 6, 1, G), R(3, 16, 7, 16, 2.5, K), R(9, 12, 8, 24, 2.5, K), R(31, 12, 8, 24, 2.5, K), R(38, 16, 7, 16, 2.5, K)));
  add("bicycle", "Bicycle", "mountain bike|road bike|gear bike|bicycle|cycle|bmx",
    L("M11 24a9.500 9.500 0 1 1-.1 0zM37 24a9.500 9.500 0 1 1-.1 0z", K, 3.5), L("M11 33.500l8-14h13l5 14M19 19.500l6 14H11M32 19.500l-7 14M15 15h8M32 19.500l-3-9h6", Rd, 3));
  add("motorbike", "Motorbike or scooter", "motor ?(?:bike|cycle)|scooter|scooty|activa|bullet|bike",
    C(10, 34, 9, K), C(38, 34, 9, K), C(10, 34, 3.500, S), C(38, 34, 3.500, S), L("M38 34l-7-23h-5", K, 3.200),
    P("M7 27c3-6 9-7 15-5l5 1 4-7h6l1 8-6 4-4 9H18l-3-8z", Rd), R(10, 19, 14, 6, 3, K));
  add("car", "Car", "jeep|suv|car",
    P("M4 35V25l6-2 6-10a4 4 0 0 1 3-2h13a4 4 0 0 1 3 2l6 10 4 2v10z", B), P("M19 15h5v8H14zM28 15h4l5 8h-9z", A), R(40, 27, 4, 3.500, 1, Y),
    C(13, 35, 6.500, K), C(35, 35, 6.500, K), C(13, 35, 2.500, S), C(35, 35, 2.500, S));
  add("guitar", "Guitar", "ukulele|mandolin|violin|guitar",
    ...turned(38, 24, 25, R(21.500, 1, 5, 24, 1, T), R(19.500, -2, 9, 9, 2, K), C(24, 27, 9.500, O), C(24, 37, 12.500, O), C(24, 30, 4.500, K), R(19, 40, 10, 3, 1.500, K), L("M24 8v32", S, 1.200)));
  add("piano", "Keyboard instrument", "casio keyboard|music(?:al)? keyboard|synthesi[sz]er|harmonium|piano|synth",
    R(3, 11, 42, 28, 4, K), R(7, 19, 34, 16, 1, S), L("M12.700 19v16M18.400 19v16M24 19v16M29.600 19v16M35.300 19v16", G, 1),
    R(10.700, 19, 4, 9, 1, K), R(16.400, 19, 4, 9, 1, K), R(27.600, 19, 4, 9, 1, K), R(33.300, 19, 4, 9, 1, K), C(10, 15, 1.500, Rd));
  add("teddy", "Toy", "stuffed \\w+|teddy bear|soft toy|plush(?:ie)?|teddy|doll|toy",
    C(12, 12, 8, T), C(36, 12, 8, T), C(12, 12, 3.500, H), C(36, 12, 3.500, H), C(24, 26, 18, T), E(24, 33, 10, 8, H),
    C(17, 22, 2.400, K), C(31, 22, 2.400, K), E(24, 29, 3.800, 2.700, K), L("M24 31v4M20 36q4 3 8 0", K, 1.700));
  add("blocks", "Blocks and puzzles", "building blocks|rubik(?: s)? cube|rubik|blocks|lego|cube",
    R(16, 6, 6, 6, 1.500, B), R(26, 6, 6, 6, 1.500, B), R(12, 11, 24, 13, 2, B), R(10, 19, 8, 7, 1.500, Rd), R(30, 19, 8, 7, 1.500, Rd), R(5, 24, 38, 20, 3, Rd), R(11, 30, 26, 4, 2, "#f9797e"));
  add("chess", "Board game", "playing cards|pokemon cards|trading cards|board game|monopoly|scrabble|carrom|chess|cards|ludo|uno",
    P("M17 40c3-4 4-10 3-16h-3v-4h3c-2-2-3-4-3-6a7 7 0 0 1 14 0c0 2-1 4-3 6h3v4h-3c-1 6 0 12 3 16z", K), R(12, 38, 24, 7, 2.500, K), L("M21 12a4 4 0 0 1 3-3", S, 2));
  add("hammer", "Tools", "tool ?(?:box|kit|set)|screwdriver|spanner|wrench|hammer|drill|plier|tool|saw",
    ...turned(42, 24, 24, R(20.500, 14, 7, 33, 3.500, T), R(12, 4, 22, 13, 2.500, G), R(7, 3, 8, 15, 2.500, "#6c7689"),
      P("M32 4c8 0 13 5 14 13-4-4-8-5-14-4z", G)));
  add("coin", "Coins and collectibles", "banknote|currency|medal|coin",
    C(24, 24, 20, Y), C(24, 24, 14.500, "#f0a500"), P("M24 13l3.200 7 7.600.800-5.700 5.100 1.600 7.500-6.700-3.800-6.700 3.800 1.600-7.500-5.700-5.100 7.600-.800z", W));
  add("gift", "Gift", "hamper|gift",
    R(7, 20, 34, 25, 3, Rd), R(4, 13, 40, 9, 2, "#b3262b"), R(21, 13, 6, 32, 0, Y), L("M23 12c-3-9-14-9-11-2 1 3 7 2 11 2zM25 12c3-9 14-9 11-2-1 3-7 2-11 2z", Y, 3.200));
}

// The die-cut look: a soft shadow, then a white edge, then the picture.
function stickerSVG(art) {
  const edge = colour => art.map(([shape, fill, , width = 0]) =>
    `<${shape} fill="${fill === "none" ? "none" : colour}" stroke="${colour}" stroke-width="${width + 6}"/>`).join("");
  const face = art.map(([shape, fill, stroke, width]) =>
    `<${shape} fill="${fill}"${stroke ? ` stroke="${stroke}" stroke-width="${width}"` : ""}/>`).join("");
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="-5 -5 58 58" width="116" height="116" stroke-linecap="round" stroke-linejoin="round">` +
    `<g opacity=".22" transform="translate(0 1.500)">${edge("#000")}</g>${edge("#fff")}${face}</svg>`;
}

const stickerURLs = new Map();
function stickerURL(id) {
  if (!stickerURLs.has(id)) stickerURLs.set(id, "data:image/svg+xml," + encodeURIComponent(stickerSVG(STICKERS[id].art)));
  return stickerURLs.get(id);
}

// ---------- guessing from the name ----------
const PATTERNS = Object.entries(STICKERS).map(([id, s]) => [id, new RegExp(`(?<= )(?:${s.words})(?:e?s)?(?= )`, "g")]);
// Words that turn a thing into something made for it: a "laptop stand" is no laptop.
const ACCESSORY = / (?:case|cover|skin|guard|protector|glass|stand|holder|mount|strap|band|belt|chain|pouch|sleeve|box|remote|pad|shelf|rack|cushion|cleaner|string|pick|manual|poster|sticker)s? /;
const guesses = new Map();

// In English the last noun names the thing ("table lamp" is a lamp), so the
// match that ends latest wins, and the longer one if two end together.
// Returns a sticker's id, or null when the name gives no good clue.
function guessSticker(name) {
  if (guesses.has(name)) return guesses.get(name);
  const text = (" " + String(name).toLowerCase().replace(/[^a-z0-9]+/g, " ").trim() + " ")
    .replace(/^ (?:(?:\d+|a|an|my|old|new|one|two) )*(?:set|box|pair|pack|bunch|lot|collection|stack|bag)s? of /, " ")
    .split(/ (?:with|for|from|and) /)[0].trimEnd() + " ";
  let best = null;
  for (const [id, pattern] of PATTERNS)
    for (const m of text.matchAll(pattern)) {
      const end = m.index + m[0].length;
      if (!best || end > best.end || (end === best.end && m[0].length > best.length)) best = {id, end, length: m[0].length};
    }
  const id = best && !ACCESSORY.test(text.slice(best.end)) ? best.id : null;
  if (guesses.size > 2000) guesses.clear();
  guesses.set(name, id);
  return id;
}

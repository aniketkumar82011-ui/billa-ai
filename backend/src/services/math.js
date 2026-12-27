// Safe recursive-descent arithmetic expression evaluator (no eval/Function!)
export function evaluateMath(expression) {
  const input = String(expression || "").replace(/\s+/g, "");
  if (!input || input.length > 200) {
    throw new Error("Expression must be between 1 and 200 characters.");
  }
  if (!/^[0-9+\-*/().%^]+$/.test(input)) {
    throw new Error("Only numbers and + - * / % ^ ( ) operators are allowed.");
  }

  let pos = 0;

  function peek() {
    return input[pos];
  }

  function consume() {
    return input[pos++];
  }

  function parseExpression() {
    let value = parseTerm();
    while (peek() === "+" || peek() === "-") {
      const op = consume();
      const right = parseTerm();
      value = op === "+" ? value + right : value - right;
    }
    return value;
  }

  function parseTerm() {
    let value = parsePower();
    while (peek() === "*" || peek() === "/" || peek() === "%") {
      const op = consume();
      const right = parsePower();
      if ((op === "/" || op === "%") && right === 0) {
        throw new Error("Division by zero.");
      }
      value = op === "*" ? value * right : op === "/" ? value / right : value % right;
    }
    return value;
  }

  function parsePower() {
    const base = parseUnary();
    if (peek() === "^") {
      consume();
      const exp = parsePower();
      return Math.pow(base, exp);
    }
    return base;
  }

  function parseUnary() {
    if (peek() === "+") {
      consume();
      return parseUnary();
    }
    if (peek() === "-") {
      consume();
      return -parseUnary();
    }
    return parsePrimary();
  }

  function parsePrimary() {
    if (peek() === "(") {
      consume();
      const val = parseExpression();
      if (consume() !== ")") {
        throw new Error("Unmatched parenthesis.");
      }
      return val;
    }
    const start = pos;
    while (/[0-9.]/.test(peek() || "")) {
      consume();
    }
    const numStr = input.slice(start, pos);
    if (!numStr || numStr === ".") {
      throw new Error(`Unexpected token at position ${pos}.`);
    }
    const num = Number(numStr);
    if (!Number.isFinite(num)) {
      throw new Error("Invalid number.");
    }
    return num;
  }

  const result = parseExpression();
  if (pos !== input.length) {
    throw new Error(`Unexpected character '${input[pos]}' at position ${pos}.`);
  }
  if (!Number.isFinite(result)) {
    throw new Error("Result is not finite.");
  }
  return Number(result.toPrecision(12));
}

const LENGTH_TO_METERS = {
  mm: 0.001,
  cm: 0.01,
  m: 1,
  km: 1000,
  in: 0.0254,
  ft: 0.3048,
  yd: 0.9144,
  mi: 1609.344,
};

const WEIGHT_TO_KG = {
  mg: 0.000001,
  g: 0.001,
  kg: 1,
  ton: 1000,
  oz: 0.028349523125,
  lb: 0.45359237,
};

const DATA_TO_BYTES = {
  b: 1,
  kb: 1024,
  mb: 1024 ** 2,
  gb: 1024 ** 3,
  tb: 1024 ** 4,
};

export function convertUnit({ value, from, to, category }) {
  const f = String(from || "").toLowerCase();
  const t = String(to || "").toLowerCase();
  const num = Number(value);
  if (!Number.isFinite(num)) {
    throw new Error("Invalid numeric value.");
  }

  if (category === "temperature" || ["c", "f", "k"].includes(f)) {
    let celsius;
    if (f === "c") celsius = num;
    else if (f === "f") celsius = (num - 32) * (5 / 9);
    else if (f === "k") celsius = num - 273.15;
    else throw new Error(`Unsupported temperature unit '${from}'.`);

    let out;
    if (t === "c") out = celsius;
    else if (t === "f") out = celsius * (9 / 5) + 32;
    else if (t === "k") out = celsius + 273.15;
    else throw new Error(`Unsupported temperature unit '${to}'.`);
    return Number(out.toFixed(6));
  }

  const tables = [
    { name: "length", map: LENGTH_TO_METERS },
    { name: "weight", map: WEIGHT_TO_KG },
    { name: "data", map: DATA_TO_BYTES },
  ];

  for (const tbl of tables) {
    if (category && category !== tbl.name) continue;
    if (f in tbl.map && t in tbl.map) {
      const base = num * tbl.map[f];
      return Number((base / tbl.map[t]).toPrecision(10));
    }
  }

  throw new Error(`Unsupported conversion from '${from}' to '${to}'.`);
}

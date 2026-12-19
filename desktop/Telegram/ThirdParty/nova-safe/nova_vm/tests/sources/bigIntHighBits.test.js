function check(actual, expected) {
  if (actual !== expected) {
    throw new Error("expected " + expected + ", got " + actual);
  }
}

const high = 0x10000000000000000n;
check(1n << 63n, high / 2n);
check(-2n << 63n, -high);
check(2n >> -63n, high);
check(high | 1n, high + 1n);
check(1n ^ high, high + 1n);
check((high + 1n) & -2n, high);
check(-1n & -high, -high);

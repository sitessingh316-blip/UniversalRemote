#!/usr/bin/env python3
"""Flipper-IRDB (CC0) ke .ir files -> app/src/main/assets/{tv,dth,ac}.json
Usage: python3 -I build_codes.py <Flipper-IRDB folder> <assets folder>"""
import sys, os, json, glob, re

def bits(v, n): return [(v >> i) & 1 for i in range(n)]            # LSB first

def pdist(hm, hs, mark, one, zero, data):                          # pulse distance
    out = [hm, hs]
    for b in data: out += [mark, one if b else zero]
    return out + [mark]

def merge(levels):                                                 # [(on, us)] -> mark/space list
    out, last = [], None
    for on, us in levels:
        if last is None and not on: continue
        if on == last: out[-1] += us
        else: out.append(us); last = on
    return out if len(out) % 2 else out[:-1]

def encode(proto, a, c):
    a32 = int.from_bytes(bytes(a), 'little'); c32 = int.from_bytes(bytes(c), 'little')
    nec = lambda d: (38000, pdist(9000, 4500, 560, 1690, 560, d))
    A, C = a32 & 0xFF, c32 & 0xFF
    if proto == 'NEC':    return nec(bits(A,8)+bits(A^0xFF,8)+bits(C,8)+bits(C^0xFF,8))
    if proto == 'NECext': return nec(bits(a32 & 0xFFFF,16)+bits(c32 & 0xFFFF,16))
    if proto == 'NEC42':  x=a32 & 0x1FFF; return nec(bits(x,13)+bits(x^0x1FFF,13)+bits(C,8)+bits(C^0xFF,8))
    if proto == 'NEC42ext': return nec(bits(a32,26)+bits(c32,16))
    if proto == 'Samsung32': return (38000, pdist(4500,4500,560,1690,560, bits(A,8)+bits(A,8)+bits(C,8)+bits(C^0xFF,8)))
    if proto == 'Pioneer': return (40000, pdist(8500,4225,500,1500,500, bits(A,8)+bits(A^0xFF,8)+bits(C,8)+bits(C^0xFF,8)+[0]))
    if proto == 'RCA':    x=a32 & 0xF; return (38000, pdist(4000,4000,500,2000,1000, bits(x,4)+bits(C,8)+bits(x^0xF,4)+bits(C^0xFF,8)))
    if proto in ('SIRC','SIRC15','SIRC20'):
        n = {'SIRC':5,'SIRC15':8,'SIRC20':13}[proto]
        f = [2400,600]
        for b in bits(c32 & 0x7F,7)+bits(a32,n): f += [1200 if b else 600, 600]
        f = f[:-1]; gap = max(10000, 45000-sum(f))
        return (40000, f+[gap]+f+[gap]+f)
    if proto in ('RC5','RC5X'):
        T=889
        d=[1, 0 if proto=='RC5X' else 1, 0] + bits(a32 & 0x1F,5)[::-1] + bits(c32 & 0x3F,6)[::-1]
        lv=[]
        for b in d: lv += [(False,T),(True,T)] if b else [(True,T),(False,T)]
        return (36000, merge(lv))
    if proto == 'RC6':
        T=444
        lv=[(True,6*T),(False,2*T),(True,T),(False,T)]
        for _ in range(3): lv += [(False,T),(True,T)]
        lv += [(False,2*T),(True,2*T)]                              # toggle = 0
        for b in bits(A,8)[::-1]+bits(C,8)[::-1]: lv += [(True,T),(False,T)] if b else [(False,T),(True,T)]
        return (36000, merge(lv))
    if proto == 'Kaseikyo':
        ident=(a32>>24)&3; vendor=(a32>>8)&0xFFFF; g1=(a32>>4)&0xF; g2=a32&0xF; cmd=c32&0x3FF
        vp = vendor ^ (vendor>>8); vp = (vp ^ (vp>>4)) & 0xF
        d=[vendor&0xFF, vendor>>8, vp|(g1<<4), g2|((cmd&0xF)<<4), (ident<<6)|(cmd>>4)]
        d.append(d[2]^d[3]^d[4])
        return (37000, pdist(3456,1728,432,1296,432, [x for byte in d for x in bits(byte,8)]))
    return None

def parse(path):
    """-> [[button, freq, [pattern]]]"""
    out, cur, seen = [], {}, {}
    def flush():
        if 'name' not in cur: return
        try:
            if cur.get('type') == 'raw':
                f = int(cur['frequency']); p = [int(x) for x in cur['data'].split()]
            else:
                r = encode(cur['protocol'], bytes.fromhex(cur['address']), bytes.fromhex(cur['command']))
                if not r: return
                f, p = r
        except (KeyError, ValueError): return
        name = cur['name'].strip()
        if name.lower() == 'unknown' or not p or min(p) <= 0 or sum(p) > 1_900_000: return
        seen[name] = seen.get(name, 0) + 1
        if seen[name] > 1: name += f' {seen[name]}'
        out.append([name, f, p])
    for line in open(path, encoding='utf-8', errors='ignore'):
        line = line.strip()
        if line.startswith('#'): flush(); cur.clear(); continue
        if ':' not in line: continue
        k, v = (x.strip() for x in line.split(':', 1))
        if k == 'name': flush(); cur.clear()
        cur[k] = v
    flush()
    return out

def folder(root, sub):
    res = []
    base = os.path.join(root, sub)
    for brand in sorted(os.listdir(base), key=str.lower):
        d = os.path.join(base, brand)
        if not os.path.isdir(d): continue
        seen = []
        for f in sorted(glob.glob(glob.escape(d) + '/**/*.ir', recursive=True)):
            b = parse(f)
            if b and b not in seen:
                seen.append(b)
                res.append({'brand': brand.replace('_', ' '), 'model': os.path.basename(f)[:-3].replace('_', ' '), 'keys': b})
    return res

def main(root, assets):
    plus = os.path.join(root, '_Converted_', 'IR_Plus')
    india = []
    for brand, model, rel in [('Tata Play (Tata Sky)', 'Remote 1', 'T/TATA SKY/DVB-TYPE1.ir'),
                              ('Airtel Digital TV', 'Remote 1', 'A/AIRTEL/STB2.ir'),
                              ('Airtel Digital TV', 'Remote 2', 'A/AIRTEL/S8300.ir'),
                              ('d2h (Videocon)', 'Remote 1', 'V/VIDEOCON/SAT.ir')]:
        india.append({'brand': brand, 'model': model, 'keys': parse(os.path.join(plus, rel))})
    data = {'tv': folder(root, 'TVs'), 'dth': india + folder(root, 'Cable_Boxes'), 'ac': folder(root, 'ACs')}
    os.makedirs(assets, exist_ok=True)
    for k, v in data.items():
        json.dump(v, open(os.path.join(assets, k + '.json'), 'w'), separators=(',', ':'))
        print(k, 'remotes:', len(v), 'brands:', len({x['brand'] for x in v}))

main(sys.argv[1], sys.argv[2])

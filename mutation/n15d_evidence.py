#!/usr/bin/env python3
"""Print what the control and mutated runs did to GuardCtxTest.n15c / n15d, as one '@@N15D' JSON line."""
import glob, json, sys, xml.etree.ElementTree as ET
out = sys.argv[1]; res = {}
for label in ('control', 'mutated'):
    r = {}
    for f in glob.glob(f'{out}/{label}-xml/TEST-*GuardCtxTest.xml'):
        for tc in ET.parse(f).getroot().iter('testcase'):
            if tc.get('name').split('_')[0] in ('n15c', 'n15d', 'n15a', 'n15b'):
                fl = tc.find('failure') if tc.find('failure') is not None else tc.find('error')
                r[tc.get('name').split('_')[0]] = dict(time=tc.get('time'), failed=fl is not None,
                    etype=fl.get('type') if fl is not None else None,
                    message=(fl.get('message') or '')[:600] if fl is not None else None,
                    stack_head=(fl.text or '').split('\n')[:9] if fl is not None else None)
    res[label] = r
print('@@N15D ' + json.dumps(res, separators=(',', ':')))

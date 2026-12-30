#!/usr/bin/env python3
"""Prints the tests that failed as GitHub annotations, so the reason shows on the page of the run without opening the log."""
import glob
import sys
import xml.etree.ElementTree as ET

LIMIT = 10  # GitHub shows ten annotations per step


def escape(text, title=False):
    text = text.replace('%', '%25').replace('\r', '').replace('\n', '%0A')
    return text.replace(':', '%3A').replace(',', '%2C') if title else text


def failures(folder):
    for path in sorted(glob.glob(f'{folder}/TEST-*.xml')):
        for case in ET.parse(path).getroot().iter('testcase'):
            for problem in [*case.findall('failure'), *case.findall('error')]:
                reason = problem.get('message') or problem.text or problem.get('type') or ''
                yield f"{case.get('classname', '').rsplit('.', 1)[-1]}.{case.get('name')}", reason.strip()[:900]


found = list(failures(sys.argv[1] if len(sys.argv) > 1 else 'target/surefire-reports'))
for name, reason in found[:LIMIT]:
    print(f'::error title={escape(name, True)}::{escape(reason)}')
print(f'{len(found)} failed')

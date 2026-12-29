#!/usr/bin/env python3
# ── Header ──────────────────────────────────────────────────────────────────
# Description: UserPromptSubmit hook. Opens the approval gate of a session only when the whole reply
#   is a clear yes: an approval word, then at most action verbs from a closed list, each with words of
#   a closed list, step numbers, command names or code names after it (only a verb that carries the work
#   out takes them). Every other reply, any with a question mark included, leaves the gate closed.
# Usage: run by Claude Code with the hook event as JSON on stdin; no arguments.
# Uses: python3 standard library.
# Env: None.
# Input: the hook event on stdin (session_id, prompt).
# Outputs: removes the marker /tmp/claude-approved/<session_id> and creates it again for a clear yes;
#   prints nothing.
# Returns: 0; 1 for an unreadable event, after which the caller closes the gate of every session.
# ────────────────────────────────────────────────────────────────────────────
import json
import re
import sys
from pathlib import Path

MARKERS = Path('/tmp/claude-approved')

OPENING = re.compile(r'так+|ага|окей|ок|ok(ay)?|угу|гаразд|давай|yes|yep|yeah|sure|approved?|роб[иі]|виконуй'
                     r'|proceed|confirm(ed)?|підтверджую')
OPENING_PHRASES = {('do', 'it'), ('go', 'ahead')}
JOINERS = {'і', 'й', 'та', 'and', 'then'}
# The verbs that carry proposed work out; only they may be followed by words.
CARRY = set('''
    виконуй виконати роби зроби запускай запусти перезапускай проганяй прожени повтори записуй запиши пиши напиши
    готуй підготуй продовжуй починай почни затверджую погоджую погоджуюсь приймаю згоден згодна закривай закрий
    познач перевіряй перевір тестуй протестуй вноси внеси бери дістань завантажуй go do proceed run apply start
    approve confirm continue
'''.split())
VERBS = set('''
    виконуй виконати роби зроби давай затверджую погоджую погоджуюсь приймаю згоден згодна запускай запусти
    проганяй прожени записуй запиши виправляй виправ виправи поправ продовжуй починай почни додавай додай вноси
    внеси зберігай збережи бери готуй підготуй створюй створи досліджуй пиши напиши закривай закрий познач
    оновлюй онови прибирай прибери видаляй видали перенось перенеси повтори перевіряй перевір тестуй протестуй
    коміть іди йди завантажуй перезапускай заміняй зливай допиши переписуй перепиши дістань
    go do proceed run apply fix continue start approve confirm
'''.split())
WORDS = set('''
    план плану пункт пункту пункти крок кроку кроки вузол вузла фазу фази фаза батч батчу батчі варіант повний
    повністю весь все всі сі ci тести тестів тест юніт інтеграційні спеку спеки спека playwright зміни правки
    виправлення коміт це цей його її їх далі тепер потім з із на по для черзі чергою обидві обидва через haiku
    агента агентом задачу задачі задача файл файли перший другий наступний наступне код ревю повторне рядок
    перелік правок виконаним закриття рішення класи хайку e2e етап ці дві два три скріншот it all the plan step
    this that them now ahead changes tests fixes with from
'''.split())
REFERENCE = re.compile(r'\d+(\.\d+)*[a-zа-яіїє]?|[a-z]+-\d+|/[a-z][a-z-]*|[A-Za-z]*[a-z][A-Z][A-Za-z0-9]*')


def is_clear_yes(reply):
    if '?' in reply:
        return False
    tokens = [t.strip('.') for t in re.split(r'[\s,;:!—–]+|(?<!\S)-(?!\S)', reply)]
    tokens = [t for t in tokens if t]
    words = [t.lower() for t in tokens]
    if tuple(words[:2]) in OPENING_PHRASES:
        start, takes_words = 2, True
    elif words and OPENING.fullmatch(words[0]):
        start, takes_words = 1, False
    else:
        return False
    for token, word in zip(tokens[start:], words[start:]):
        if word in VERBS:
            takes_words = word in CARRY
        elif word in JOINERS or OPENING.fullmatch(word):
            continue
        elif not (takes_words and (word in WORDS or REFERENCE.fullmatch(token))):
            return False
    return True


def main():
    event = json.load(sys.stdin)
    session = event['session_id']
    if not re.fullmatch(r'[A-Za-z0-9_-]+', session):
        raise ValueError('unexpected session id')
    marker = MARKERS / session
    marker.unlink(missing_ok=True)
    if is_clear_yes(event.get('prompt') or ''):
        MARKERS.mkdir(exist_ok=True)
        marker.touch()


if __name__ == '__main__':
    main()

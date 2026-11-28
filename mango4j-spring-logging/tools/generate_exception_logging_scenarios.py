#!/usr/bin/env python3
"""Generates the exception logging scenarios report from the output of ExceptionLoggingScenariosTest.

Run the test first (it writes each scenario's captured log output to target/scenario-output/):

    mvn -o test -Dtest=ExceptionLoggingScenariosTest     (in mango4j-spring-logging)
    python3 tools/generate_exception_logging_scenarios.py   (in mango4j-spring-logging)

The report is written to EXCEPTION_LOGGING_SCENARIOS.md in the module and to the docs page
documentation/docs/logging/scenarios.md,
or to the paths given as arguments. Each scenario's Setup is taken from the test fixtures.
"""
import json, os, sys, xml.etree.ElementTree as ET
from pathlib import Path
HERE = Path(__file__).resolve().parent
MOD = str(HERE.parent)                       # mango4j-spring-logging
REPO = HERE.parents[1]                       # repository root
OUTS = sys.argv[1:] or [
    f'{MOD}/EXCEPTION_LOGGING_SCENARIOS.md',
    str(REPO / 'documentation/docs/logging/scenarios.md'),
]
D = {
 'singleMethod_default_logsMessageCauseAndStackTrace': ('', 'One ERROR entry. The log message is empty: `exception` (`class`, `message`) and `stacktrace` carry the message `boom`, so it is not repeated. `stacktrace` is an object (`exception`, `message`, `frames`) with the cause nested inside it as `stacktrace.cause`, which has the same shape. There is no top-level `cause`.'),
 'singleMethod_emptyDetail_logsNothing': ('Method with `@LoggableMethod(logException = {})` throws.', 'Nothing logged. The exception still propagates to the caller.'),
 'singleMethod_classNameOnly_noMessageNoStackTrace': ('`@LoggableMethod(logException = {CLASS_NAME})`, message is `boom-secret`.', '`exception` has only the `class`, written by `CLASS_NAME` (which creates the object by itself); the message text and the stack trace are absent.'),
 'singleMethod_messageOnly_noCauseNoStackTrace': ('', '`{MESSAGE}` has neither EXCEPTION nor STACK_TRACE to put the message in, so the message `boom` becomes the log message. There is no `exception` or `stacktrace` node, and no cause.'),
 'singleMethod_stackTraceOnly_stackTraceWithoutExceptionNode': ('', '`stacktrace` has the exception class and its `frames` but no `message` (MESSAGE is not selected); there is no `exception` node and the log message is empty.'),
 'singleMethod_stackTraceOnly_neverLeaksMessagesFromTheExceptionOrItsCauses': ('', '`stacktrace` has the exception class and frames only: no `message` and no nested `cause` (CAUSE is not selected). Neither message appears anywhere.'),
 'singleMethod_messageAndStackTrace_messageIsInTheStackTraceOnly': ('', '`stacktrace.message` is `boom-MSG`. There is no `exception` node (EXCEPTION is not selected), the log message is empty because the stack trace carries the message, and there is no nested cause: CAUSE is not selected.'),
 'singleMethod_messageCauseAndStackTrace_causeNodeHasMessageAndOwnTrace': ('', 'No `exception` node (EXCEPTION is not selected) and an empty log message. `stacktrace` has `exception`, `message` and `frames`, with the cause nested as `stacktrace.cause` (its own `exception`, `message` and `frames`).'),
 'singleMethod_causeAndStackTrace_causeNodeHasClassNamesOnly': ('', 'The top `stacktrace` and the nested `cause` both have `exception` and `frames` but no `message`; no message appears anywhere.'),
 'singleMethod_classNameAndStackTrace_traceHasNoMessages': ('', '`exception.class` is the class name; `stacktrace` has the class and frames, with no `message` and no nested cause (CAUSE is not selected). The log message is empty.'),
 'cause_messageAndCause_causeIsNestedInTheStackTraceWithItsOwnMessage': ('', '`stacktrace.message` is `boom` (no EXCEPTION, so no `exception` node). The cause is nested inside the stack trace (`stacktrace.cause`) with its `exception`, `message` (`inner`) and `frames`; there is no top-level `cause`.'),
 'cause_withoutStackTrace_doesNothing': ('', 'CAUSE only adds to STACK_TRACE: without it nothing about the cause is logged. With neither EXCEPTION nor STACK_TRACE the message `boom` is the log message; there is no `exception`, `stacktrace` or `cause`, and `inner` appears nowhere.'),
 'cause_chainOfThreeExceptions_nestedOneInsideTheOther': ('', "`stacktrace.message` is outer; `stacktrace.cause.message` is middle; `stacktrace.cause.cause.message` is inner. Each cause is nested inside its parent's trace."),
 'cause_causeWithoutMessage_exceptionHasNoMessage': ('', 'The nested cause has `exception` `java.lang.IllegalArgumentException` and no `message`.'),
 'cause_selectedButExceptionHasNoCause_nothingAppended': ('', '`exception.message` and `stacktrace.message` are `boom`; `stacktrace` has no `cause`.'),
 'cause_defaultDetail_causeNodeHasItsOwnStackTrace': ('', 'The top `stacktrace` has no `Caused by` entries; `stacktrace.cause` has its own `exception`, `message` (`inner`) and `frames`.'),
 'cause_deepChainWithStackTraceOnly_eachCauseIsNestedInItsParentsTrace': ('', 'Each level is a `cause` object inside its parent, with `exception` and `frames` but no `message`; none of the messages appear.'),
 'cause_depthLimit_onlyFiveNestedLevels': ('', 'The causes nest five deep (`level-1` … `level-5`); `level-6` and `level-7` are not logged.'),
 'loggableClassChain_default_exceptionNodeIsOnlyForTheThrownExceptionAndIsMasked': ('', '`exception` is only for the thrown `PaymentDeclinedException` (`class`, `message` and the fields, card masked as `4111********1111`). The causes, nested in `stacktrace.cause`, have `exception` (just the class name), `message` and `frames` but no `@LoggableField` values. The raw card number, the account number and `failedAttempts` appear nowhere.'),
 'loggableClassException_exceptionAndCauseWithoutStackTrace_noCauseIsLogged': ('', '`exception` with the `message` and the masked fields only. CAUSE has no effect without STACK_TRACE, so no cause (and no stack trace) is logged.'),
 'singleMethod_messageAndCause_causeIsNestedInTheStackTrace': ('', '`stacktrace.message` is `boom` (no `; Cause:` suffix); the cause is `stacktrace.cause` with `message` `inner` and its own frames.'),
 'precedence_onExceptionOverridesLogException': ('`@OnException(type = IOException.class, detail = {CLASS_NAME})` on a method with `@LoggableMethod(logException = {MESSAGE})`; throws `IOException("disk-secret")`.', 'Class name only; the message text is absent.'),
 'precedence_onExceptionNotMatching_fallsBackToLogException': ('Same method, but throws `IllegalStateException` (no rule matches).', 'Falls back to `@LoggableMethod(logException = {MESSAGE})`: with no EXCEPTION or STACK_TRACE the message `boom` is the log message.'),
 'precedence_globalRuleOverridesLogException': ('Global rule `.on(IllegalStateException.class, CLASS_NAME)`; the method is a plain `@LoggableMethod` (default detail).', 'Class name only; message and stack trace absent.'),
 'precedence_globalRuleWithNoDetail_logsNothing': ('Global rule `.on(IllegalStateException.class)` (no detail); the method is a plain `@LoggableMethod`.', 'Nothing logged.'),
 'precedence_globalRuleNotMatching_fallsBackToLogException': ('Global rule `.on(IOException.class, CLASS_NAME)` only; the method throws `IllegalStateException` and has `@LoggableMethod(logException = {MESSAGE})`.', 'Falls back to the method: the log message is `boom`.'),
 'precedence_onExceptionOverridesGlobalRule': ('Global rule `.on(IOException.class)` (no detail), but the method has `@OnException(type = IOException.class, detail = {CLASS_NAME})`.', '`@OnException` wins: class name is logged.'),
 'onException_emptyDetail_logsNothingForTheMatchingType': ('', "Nothing logged: the rule's empty detail applies to `IllegalStateException`."),
 'onException_typeArray_ruleAppliesToEveryListedType': ('', 'Class name only (`java.lang.IllegalStateException`); `boom-MSG` and the stack trace are absent. The `type` array lists two types and either one matches.'),
 'onException_defaultType_matchesAnyException': ('', '`type` defaults to `Throwable`, so the rule matches `IOException`: the rule is `{MESSAGE}`, so the log message is `disk full` (no `exception` or `stacktrace`), overriding `logException = {}`.'),
 'onException_repeated_mostSpecificRuleWins_broadRuleDeclaredFirst': ('', 'The most specific rule wins, not the first one declared: the broad `RuntimeException` rule is written first, but the `IllegalStateException` rule is the closer match, so the message `boom-MSG` is logged.'),
 'onException_repeated_mostSpecificRuleWins_specificRuleDeclaredFirst': ('', 'The same rules written the other way round give the same result: the `IllegalStateException` rule wins, message `boom-MSG`.'),
 'onException_repeated_theBroaderRuleStillAppliesToOtherSubclasses': ('', 'For an `IllegalArgumentException` only the `RuntimeException` rule matches, so the broader rule still applies to the other subclasses: class name only.'),
 'onException_nearestSuperclassRuleWins_amongSeveralRegardlessOfOrder': ('', 'Rules for `Exception`, `Throwable` and `RuntimeException`, written in that order: `PaymentException` extends `RuntimeException`, so the nearest superclass rule applies (the log message is `card declined`, no stack trace), not the `Exception` rule that is written first.'),
 'onException_exactClassRuleBeatsAnyRuleForASuperclass': ('', 'A rule for the exact class `PaymentException` beats the rule for `RuntimeException`: the message `card declined` is logged, not the class name.'),
 'precedence_globalRules_mostSpecificTypeWins_whateverOrder': ('', 'Global rules also use the most specific match: `IllegalStateException` is declared after `RuntimeException`, but it wins, so the message `boom-MSG` is logged.'),
 'precedence_globalRuleWithSeveralTypes_appliesToEachListedTypeAndItsSubclasses': ('Global rule `.on(List.of(IOException.class, ValidationException.class), CLASS_NAME)`; the method is a plain `@LoggableMethod` (default detail). Throws `RequiredFieldException`, a subclass of `ValidationException`.', 'The hierarchy: `FieldValidationException` and `SchemaValidationException` extend `ValidationException`, and `RequiredFieldException` extends `FieldValidationException`. The one rule covers every listed type and their subclasses: `exception.class` only, no message and no stack trace.'),
 'onException_ruleForASuperclass_matchesSubclasses': ('', '`PaymentException` is a subclass of `RuntimeException`, so the rule matches: message `card declined`.'),
 'onException_baseRuleWithEmptyDetail_subclassWithoutARuleLogsNothing': ('`@OnException(type = ValidationException.class, detail = {})`, and a second rule `@OnException(type = FieldValidationException.class, detail = {CLASS_NAME})`. Throws `SchemaValidationException` (a `ValidationException` with no rule of its own).', 'The hierarchy: `FieldValidationException` and `SchemaValidationException` extend `ValidationException`, and `RequiredFieldException` extends `FieldValidationException`. Nothing logged. The empty rule for the base type covers its subclasses, so a subclass with no rule of its own logs nothing too.'),
 'onException_subclassWithItsOwnRule_isLoggedByThatRuleAndNotTheEmptyBaseRule': ('Same rules, but throws `FieldValidationException`, which has a rule of its own.', 'Logged by its own rule, not the empty base rule: `exception.class` only. The message `Field \'email\' is invalid` is not logged anywhere.'),
 'onException_subclassOfASubclassWithARule_usesTheNearestRule': ('Same rules, but throws `RequiredFieldException`, a subclass of `FieldValidationException` that has no rule of its own.', 'The nearest rule up its hierarchy is the `FieldValidationException` one, so it is logged with `exception.class` (its own class) only, and not silenced by the base rule.'),
 'onException_fullDetail_messageCauseNodeAndStackTraces': ('', '`stacktrace.message` `disk full`, and the cause nested inside it with its own `message` and `frames`; no `exception` node.'),
 'onException_exceptionDetail_logsMaskedLoggableClassFields': ('', '`exception` with the `message` and the masked card `4111********1111`; no stack trace.'),
 'onException_differentRulesPerType_ioExceptionGetsClassNameOnly': ('', 'The `IOException` rule applies: class name only.'),
 'onException_differentRulesPerType_paymentExceptionGetsMessageAndStackTrace': ('', 'The `PaymentException` rule applies: a `stacktrace` with the message `card declined`, and no `exception` node.'),
 'onException_overridesAnEmptyLogException_forTheMatchingType': ('', '`@OnException` overrides `logException = {}` for `IllegalStateException`: the message `boom` is logged.'),
 'onException_nonMatchingTypeFallsBackToAnEmptyLogException_nothingLogged': ('', "No rule matches `IOException`, so the method's `logException = {}` applies: nothing logged."),
 'onException_classNameAndMessage_classInExceptionAndMessageInLog': ('', '`CLASS_NAME` writes the `class` into the `exception` object and creates the object by itself: `EXCEPTION` is not needed for that. The message `boom` is the log message, because neither `EXCEPTION` nor `STACK_TRACE` is selected, so there is no container for it.'),
 'onException_parentOptsInWithEmptyDetail_onlyTheChildShowsTheException': ('', 'The parent opts in (its rule matches) but its detail is empty, so it logs nothing for the exception; only the child shows it (one `exception` node).'),
 'onException_parentOptsInWithDifferentDetail_eachItemUsesItsOwnDetail': ('', "Each item uses its own detail: the parent's `exception` has the class name only, the child's has the message."),
 'onException_parentRuleForAnotherType_doesNotOptIn_childExceptionStaysOnTheChild': ('', "The parent's rule is for `IOException`, so it does not opt in: the exception appears only under the child."),
 'parentPropagatesChildException_loggedOnceAtChild': ('Parent (no `@OnException`) calls a child that throws; parent lets it propagate.', 'One entry; the exception appears once, under the child (`called`). The parent has no `exception` node.'),
 'parentWithMatchingOnException_exceptionNodeOnBothItems': ('Same, but the parent has `@OnException(type = PaymentException.class, detail = {MESSAGE, EXCEPTION})`.', 'The exception is recorded on the child and on the parent (two `exception` nodes); the log message is empty, because both carry the message.'),
 'parentWrapsChildException_wrapperLoggedByParentAndChildKeepsOriginal': ('Parent catches the child exception and throws `RuntimeException("order failed", cause)`.', 'Wrapper is a different instance, so the parent logs it as well as the child (two `exception` nodes).'),
 'parentThrowsUnrelatedExceptionWithoutCause_childDetailsStillLogged': ('Parent catches the child exception and throws a NEW `IllegalStateException("order failed")` with **no cause**, so the child exception is not nested in it. Child has `@LoggableMethod(logException = {MESSAGE, CAUSE, STACK_TRACE})`.', "Child exception is still logged under the child (`called`), and the parent logs its own exception. The parent's `exception.message` is `order failed` and the child's `stacktrace.message` is `card declined`; the log message is empty because both are in the output."),
 'childWithEmptyDetailParentThrowsUnrelatedException_onlyParentExceptionLogged': ('Same, but the child has `@LoggableMethod(logException = {})`.', 'Only the parent\'s new exception is logged; the child exception (`card-secret`) appears nowhere.'),
 'exceptionPropagatesThroughTwoParents_loggedOnce': ('Grandparent -> parent -> child; the child throws and both parents let it propagate.', 'Logged once, at the child.'),
 'childWithEmptyDetailPropagatesThroughPlainParent_nothingLoggedAtAll': ('Child has `@LoggableMethod(logException = {})`; parent (default detail) lets it propagate.', 'Nothing logged at all. The child logs nothing by choice and the parent skips the same instance.'),
 'childWithEmptyDetailWrappedByParent_wrapperIsLogged': ('Child has `@LoggableMethod(logException = {})`; parent wraps it in a new exception.', 'The parent logs the wrapper (`exception.message` `outer failed`).'),
 'globalRuleDoesNotMakeParentRerecordChildException': ('A global rule matches the exception; parent has no `@OnException`.', 'Still logged once: only `@OnException` makes a parent re-record.'),
 'loggableClassException_default_classMessageAndExceptionFieldsLoggedTogether': ('Exception class is `@LoggableClass` with a `@LoggableField`; plain `@LoggableMethod` (default detail).', 'One `exception` object: the `class` (the exception class name), the `message` (`secret failure`) and the structured fields (`code: X-42`).'),
 'loggableClassException_exceptionOnly_fieldsWithoutClassOrMessage': ('Same exception, `@LoggableMethod(logException = {EXCEPTION})`.', '`exception` has only the fields (`code: X-42`): no `class`, no `message` and no stack trace.'),
 'loggableClassException_messageOnly_messageWithoutFields': ('Same exception, `@LoggableMethod(logException = {MESSAGE})`.', 'The message `secret failure` is the log message; there is no `exception` node, and `X-42` appears nowhere.'),
 'loggableClassException_classNameOnly_fieldsAreNotLogged': ('Same exception, `@LoggableMethod(logException = {CLASS_NAME})`.', '`exception` has only the `class`, written by `CLASS_NAME`; no message and no fields (those need `EXCEPTION`), and `X-42` appears nowhere.'),
}

import re as _re
TEST_SRC = open(f'{MOD}/src/test/java/ie/bitstep/mango/spring/logging/internal/ExceptionLoggingScenariosTest.java', encoding='utf-8').read()

def _balanced(text, start):
    """index of the matching close paren for the open paren at text[start]"""
    depth, i, instr = 0, start, False
    while i < len(text):
        c = text[i]
        if instr:
            if c == '\\': i += 1
            elif c == '"': instr = False
        elif c == '"': instr = True
        elif c == '(': depth += 1
        elif c == ')':
            depth -= 1
            if depth == 0: return i
        i += 1
    raise ValueError('unbalanced')

def _split_top(text):
    parts, depth, cur, instr = [], 0, '', False
    i = 0
    while i < len(text):
        c = text[i]
        if instr:
            cur += c
            if c == '\\': cur += text[i+1]; i += 1
            elif c == '"': instr = False
        elif c == '"': instr = True; cur += c
        elif c in '([{': depth += 1; cur += c
        elif c in ')]}': depth -= 1; cur += c
        elif c == ',' and depth == 0: parts.append(cur.strip()); cur = ''
        else: cur += c
        i += 1
    if cur.strip(): parts.append(cur.strip())
    return parts

def _method_body(name):
    m = _re.search(r'void ' + _re.escape(name) + r'\(', TEST_SRC)
    i = TEST_SRC.index('{', m.end()); depth = 0; instr = False; j = i
    while j < len(TEST_SRC):
        c = TEST_SRC[j]
        if instr:
            if c == '\\': j += 1
            elif c == '"': instr = False
        elif c == '"': instr = True
        elif c == '{': depth += 1
        elif c == '}':
            depth -= 1
            if depth == 0: return TEST_SRC[i+1:j]
        j += 1
    raise ValueError(name)

FIXTURES = {}
for m in _re.finditer(r'public static class (\w+) \{\n((?:\t\t@[^\n]*\n)+)\t\tpublic void call\(\)', TEST_SRC):
    FIXTURES[m.group(1)] = [l.strip() for l in m.group(2).strip().splitlines()]

THROWN_OVERRIDE = {
 'cause_depthLimit_onlyFiveNestedLevels': 'new RuntimeException("level-0", new RuntimeException("level-1", /* levels 2-6 */ new RuntimeException("level-7")))',
}
LOGGABLE_CHAIN = ('new PaymentDeclinedException("Payment declined for order 1042", "1042", "4111111111111111", "05",\n'
                  '        new AccountLockedException("Account locked after 5 failed attempts", "ACC-77889900", 5,\n'
                  '            new IOException("Connection reset")))')
ROLE_NAMES = {1: ['call'], 2: ['parent', 'child'], 3: ['grandparent', 'parent', 'child']}

def setup_snippet(test_name):
    body = _method_body(test_name)
    out = []
    m = _re.search(r'ExceptionDetailResolver\.setStrategy\(ExceptionDetailRules\.builder\(\)(.*?)\.build\(\)\)', body, _re.S)
    if m:
        out.append('// ExceptionDetailStrategy bean (global rules)')
        out.append('ExceptionDetailRules.builder()')
        for on in _re.findall(r'\.on\(((?:[^()]|\([^()]*\))*)\)', m.group(1)):
            out.append(f'    .on({on.strip()})')
        out.append('    .build();')
        out.append('')
    i = body.index('run(')
    j = _balanced(body, i + 3)
    args_text = _re.sub(r'//[^\n]*', '', body[i+4:j])
    args = _split_top(args_text)
    thrown, hops = _re.sub(r'\s+', ' ', args[0]), args[1:]
    if test_name in THROWN_OVERRIDE: thrown = THROWN_OVERRIDE[test_name]
    elif 'declinedBecauseLocked' in thrown: thrown = LOGGABLE_CHAIN
    elif thrown == 'chain': thrown = THROWN_OVERRIDE.get(test_name, 'chain')
    parsed = []
    for h in hops:
        h = _re.sub(r'\s+', ' ', h)
        fx = _re.search(r'new (\w+)\(\)', h).group(1)
        wrap = None
        if h.startswith('Hop.wrapping('):
            parts = _split_top(h[len('Hop.wrapping('):-1])
            wrap = parts[1].split('->', 1)[1].strip()
            wrap = _re.sub(r'\bt\b', 'e', wrap)
        parsed.append((fx, wrap))
    names = ROLE_NAMES[len(parsed)]
    methods = []
    for idx, (fx, wrap) in enumerate(parsed):
        ann = FIXTURES[fx]
        lines = list(ann) + [f'void {names[idx]}() {{']
        if idx == len(parsed) - 1:
            lines.append(f'    throw {thrown};')
        elif wrap:
            lines += ['    try {', f'        {names[idx+1]}();', '    } catch (RuntimeException e) {', f'        throw {wrap};', '    }']
        else:
            lines.append(f'    {names[idx+1]}();')
        lines.append('}')
        methods.append('\n'.join(lines))
    out.append('\n\n'.join(methods))
    return '\n'.join(out)

def abbreviate_trace(t):
    """stacktrace object: keep exception/message/cause; keep only the first frame of each exception."""
    out = {}
    for k, v in t.items():
        if k == 'frames' and isinstance(v, list):
            out[k] = v[:1] + ([{'…': f'{len(v)-1} more frames'}] if len(v) > 1 else [])
        elif k == 'cause' and isinstance(v, dict):
            out[k] = abbreviate_trace(v)
        else:
            out[k] = v
    return out
def abbreviate(o):
    if isinstance(o, dict):
        r = {}
        for k, v in o.items():
            if k == 'stacktrace' and isinstance(v, dict):
                r[k] = abbreviate_trace(v)
            else:
                r[k] = abbreviate(v)
        return r
    if isinstance(o, list):
        return [abbreviate(x) for x in o]
    return o
def compact(o):
    return json.dumps(o, separators=(',', ':'), ensure_ascii=False)
def render(path):
    """what each adapter logs for every entry of one scenario, as JSON (frames shortened)"""
    txt = open(path, encoding='utf-8').read()
    if txt.startswith('(nothing logged)'):
        return '(nothing logged)'
    entries, cur = [], None
    for line in txt.splitlines():
        if line.startswith('LEVEL:'):
            cur = {}; entries.append(cur)
        elif line.startswith('DEFAULT:'):
            cur['default'] = line[len('DEFAULT: '):]
        elif line.startswith('MAP:'):
            cur['map'] = json.loads(line[len('MAP:     '):])
    res = []
    for e in entries:
        text = e['default']
        obj, end = json.JSONDecoder().raw_decode(text)    # the JSON, then ": " and the log message (if any)
        default_line = compact(abbreviate(obj)) + text[end:]
        res.append(
            '**`DefaultLoggerAdapter`**, the logged line:\n\n```json\n' + default_line + '\n```\n\n'
            '**`MapLoggerAdapter`**, as the Logstash JSON encoder writes it (`message` is the log message, the other fields are the structured arguments):\n\n```json\n'
            + json.dumps(abbreviate(e['map']), indent=2, ensure_ascii=False) + '\n```')
    return '\n\n'.join(res)
results = {}
for tc in ET.parse(f'{MOD}/target/surefire-reports/TEST-ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest.xml').getroot().findall('testcase'):
    results[tc.get('name')] = 'pass' if tc.find('failure') is None and tc.find('error') is None else 'FAIL'
others = {}
for cls in ['dc.DiagnosticContextExceptionDedupeTest','internal.AspectExceptionDedupeTest','internal.ExceptionDetailResolverTest','detail.ExceptionDetailStrategyTest','internal.DiagnosticContextLoggerExceptionDetailTest','internal.DiagnosticContextItemExceptionDetailTest']:
    r = ET.parse(f'{MOD}/target/surefire-reports/TEST-ie.bitstep.mango.spring.logging.{cls}.xml').getroot()
    others[cls.split('.')[-1]] = (int(r.get('tests')), int(r.get('failures')) + int(r.get('errors')))
L = ['# Exception logging — end-to-end scenarios\n',
 '*Generated from the tests, do not edit by hand. To regenerate, run `mvn -o test -Dtest=ExceptionLoggingScenariosTest` in `mango4j-logging`, then `python3 tools/generate_exception_logging_scenarios.py` in `mango4j-spring-logging`.*\n',
 'Generated from `ExceptionLoggingScenariosTest` (`mango4j-spring-logging`), which writes each scenario\'s captured output to `target/scenario-output/`. Each scenario runs the real aspect delegate, the real `DiagnosticContextLogger` and the real level strategy; '
 'the output of each scenario is what the real `DefaultLoggerAdapter` and the real `MapLoggerAdapter` log for it. Each **Setup** is the annotated method(s) the scenario runs, taken from the test fixtures (a parent `void parent()` calls `child()`; a global-rules scenario shows the `ExceptionDetailRules` bean).\n',
 'About the output:\n',
 '- **`DefaultLoggerAdapter`** logs one line: the JSON, then `: ` and the log message. It is shown on one line, as it is logged. When there is no log message the line ends in `: `.',
 '- **`MapLoggerAdapter`** passes the log message to the logger and the fields as structured arguments, so nothing is appended to the message; what you see depends on the encoder. Shown here is the event as the Logstash JSON encoder writes it: `message` is the log message and the other fields are the structured arguments. The encoder adds its own timestamp, level, logger and thread, which are left out here. The adapter adds the `logId` from the MDC (a random UUID in real logs, fixed here) and leaves out `ts`, `correlationid` and `url`.',
 '- `source` says where the entry comes from: the package, the class, the method and the line the method starts on (here, a line of the test fixture). Timestamps and response times are fixed. `stacktrace` is an object (`exception`, `message`, `frames`, and with CAUSE a nested `cause` of the same shape); frames are shortened to the first one per exception here, a real log has all of them.\n',
 f'**{len(results)} scenarios — {sum(v=="pass" for v in results.values())} passed, {sum(v!="pass" for v in results.values())} failed.**\n',
 'Two behaviours worth knowing, both visible below:\n',
 '- `MESSAGE` puts the message into the `exception` object (with `EXCEPTION`) and into `stacktrace` (with `STACK_TRACE`). With neither of those there is nowhere to put it, so it becomes the log message: the text after `: ` with the default adapter. It is the message of the first such exception in the entry, not joined with the others.',
 '- A child with `@LoggableMethod(logException = {})` that propagates through a plain parent leaves **no log entry at all** (the child logs nothing by choice; the parent skips the same instance).',
 '- When a parent opts in with `@OnException`, the exception is recorded on both items (two `exception` nodes).\n']
for i, (name, (does, exp)) in enumerate(D.items(), 1):
    p = f'{MOD}/target/scenario-output/{name}.txt'
    L.append(f'\n## {i}. `{name}` — {"✅" if results.get(name)=="pass" else "❌"}\n')
    L.append('**Setup:**\n\n```java\n' + setup_snippet(name) + '\n```\n')
    L.append(f'**Expected:** {exp}\n')
    L.append('**Log output:**\n\n' + render(p))
L.append('\n---\n\nOther unit tests for the same functionality (assert on mocks or contexts, no log output): ' +
         ', '.join(f'`{k}` ({n} tests, {"all pass" if f==0 else str(f)+" failing"})' for k, (n, f) in others.items()) + '.')
for _out in OUTS:
    open(_out, 'w', encoding='utf-8').write('\n'.join(L) + '\n')
missing = [k for k in results if k not in D]
print(len(results), 'scenarios;', 'undocumented:', missing)

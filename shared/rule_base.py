"""What every file of rules needs: the list, a way to add to it, and a pair of texts in English and Malay."""
def T(en, ms): return {"en": en, "ms": ms}

R = []
def rule(id, weight, cats, patterns, title, why, suppress=None, context=False):
    # context=True: only counts when a non-context rule also matched (a bank name alone means nothing)
    R.append(dict(id=id, contextOnly=context, weight=weight, categories=cats, patterns=patterns, suppress=suppress or [], title=title, why=why))



def pytest_configure(config):
    config.addinivalue_line("markers", "real_support_check: run draft_facts' quote-support check instead of the stub")

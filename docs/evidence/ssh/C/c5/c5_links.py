url1 = 'https://example.com/c5/plain?x=1'
url2 = 'https://example.com/m'
url3 = 'https://example.com/real-target?token=abc123456789&next=/after'
print('C5 LINKS')
print(url1)
print('\x1b]8;;' + url2 + '\x1b\\' + url2 + '\x1b]8;;\x1b\\')
print('\x1b]8;;' + url3 + '\x1b\\Click here\x1b]8;;\x1b\\')
print('END')

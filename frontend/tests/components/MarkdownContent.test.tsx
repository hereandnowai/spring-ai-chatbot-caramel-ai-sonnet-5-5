import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MarkdownContent } from '../../src/components/MarkdownContent';

const texts = (elements: NodeListOf<Element>) => [...elements].map((element) => element.textContent);

describe('MarkdownContent formatting', () => {
  it('renders paragraphs', () => {
    const { container } = render(
      <MarkdownContent text={'First paragraph.\n\nSecond paragraph.'} />,
    );

    expect(texts(container.querySelectorAll('.markdown p'))).toEqual([
      'First paragraph.',
      'Second paragraph.',
    ]);
  });

  it('renders headings', () => {
    render(<MarkdownContent text={'## Rate limits\n\n### Retrying'} />);

    expect(screen.getByRole('heading', { level: 2, name: 'Rate limits' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 3, name: 'Retrying' })).toBeInTheDocument();
  });

  it('renders ordered and unordered lists', () => {
    const { container } = render(
      <MarkdownContent text={'- one\n- two\n\n1. first\n2. second'} />,
    );

    expect(texts(container.querySelectorAll('ul > li'))).toEqual(['one', 'two']);
    expect(texts(container.querySelectorAll('ol > li'))).toEqual(['first', 'second']);
  });

  it('puts a table in a focusable scrolling container', () => {
    const { container } = render(
      <MarkdownContent text={'| Model | Use |\n|---|---|\n| small | chat |'} />,
    );

    const wrapper = container.querySelector('.markdown__table');
    expect(wrapper).toHaveAttribute('tabindex', '0');
    expect(screen.getByRole('region', { name: 'Table' })).toBe(wrapper);
    expect(wrapper!.querySelector('table')).not.toBeNull();
    expect(screen.getByRole('columnheader', { name: 'Model' })).toBeInTheDocument();
    expect(screen.getByRole('cell', { name: 'chat' })).toBeInTheDocument();
  });

  it('renders inline code', () => {
    const { container } = render(<MarkdownContent text="Set `max_tokens` lower." />);

    expect(container.querySelector('p > code')).toHaveTextContent('max_tokens');
    expect(container.querySelector('pre')).toBeNull();
  });

  it('renders a fenced block as pre code', () => {
    const { container } = render(
      <MarkdownContent text={'```python\nfor i in range(3):\n    print(i)\n```'} />,
    );

    expect(container.querySelector('pre code')?.textContent).toBe(
      'for i in range(3):\n    print(i)\n',
    );
  });

  it('keeps an unfinished fence readable, then shows a correct block once it closes', () => {
    const { container, rerender } = render(
      <MarkdownContent text={'Try this:\n\n```bash\ncurl -N http://localhost'} />,
    );
    expect(container).toHaveTextContent('Try this:');
    expect(container).toHaveTextContent('curl -N http://localhost');

    rerender(
      <MarkdownContent
        text={'Try this:\n\n```bash\ncurl -N http://localhost:8082\n```\n\nThen retry.'}
      />,
    );

    const blocks = container.querySelectorAll('pre code');
    expect(blocks).toHaveLength(1);
    expect(blocks[0].textContent).toBe('curl -N http://localhost:8082\n');
    expect(screen.getByText('Then retry.').tagName).toBe('P');
    expect(container).not.toHaveTextContent('```');
  });

  it('does not strike through text between single tildes', () => {
    const { container } = render(<MarkdownContent text="Expect ~100 ms to ~200 ms." />);

    expect(container.querySelector('del')).toBeNull();
    expect(container).toHaveTextContent('Expect ~100 ms to ~200 ms.');
  });
});

describe('MarkdownContent safety', () => {
  it.each(['http://example.com/docs', 'https://example.com/docs', 'mailto:help@example.com'])(
    'opens a %s link in a new tab',
    (url) => {
      render(<MarkdownContent text={`See [the docs](${url}).`} />);

      const link = screen.getByRole('link', { name: 'the docs' });
      expect(link).toHaveAttribute('href', url);
      expect(link).toHaveAttribute('target', '_blank');
      expect(link).toHaveAttribute('rel', 'noopener noreferrer');
    },
  );

  it.each(['javascript:alert(1)', 'data:text/html,x', '/relative', '#anchor'])(
    'shows a %s link as its text only',
    (url) => {
      const { container } = render(<MarkdownContent text={`See [the docs](${url}).`} />);

      expect(container.querySelector('a')).toBeNull();
      expect(container).toHaveTextContent('See the docs.');
    },
  );

  it('shows an image as its alt text', () => {
    const { container } = render(
      <MarkdownContent text="![diagram](https://example.com/a.png)" />,
    );

    expect(container.querySelector('img')).toBeNull();
    expect(container).toHaveTextContent('diagram');
  });

  describe.each(['<img src=x onerror=alert(1)>', '<script>alert(1)</script>'])(
    'raw HTML %s',
    (markup) => {
      it('is visible as text when it is a block', () => {
        const { container } = render(
          <MarkdownContent text={`Before.\n\n${markup}\n\nAfter.`} />,
        );

        expect(container).toHaveTextContent(markup);
        expect(container.querySelector('img, script')).toBeNull();
      });

      it('is visible as text inside a sentence', () => {
        const { container } = render(<MarkdownContent text={`The tag ${markup} is only text.`} />);

        expect(container).toHaveTextContent(`The tag ${markup} is only text.`);
        expect(container.querySelector('img, script')).toBeNull();
      });
    },
  );
});

describe('MarkdownContent copy button', () => {
  // Inner blank line and indentation, which must survive copying exactly.
  const CODE = 'def retry():\n    for attempt in range(3):\n\n        call()';
  const FENCED = `\`\`\`python\n${CODE}\n\`\`\``;

  /** jsdom has no clipboard. `undefined` stands for a browser that offers none. */
  function stubClipboard(clipboard: { writeText: (text: string) => Promise<void> } | undefined) {
    Object.defineProperty(navigator, 'clipboard', { value: clipboard, configurable: true });
  }

  /** Clicks the one button and lets the clipboard promise settle. */
  async function clickCopy() {
    await act(async () => {
      fireEvent.click(screen.getByRole('button'));
    });
  }

  const advance = (ms: number) => act(() => vi.advanceTimersByTime(ms));

  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
    Reflect.deleteProperty(navigator, 'clipboard');
  });

  it('gives every fenced block a Copy button and a focusable pre', () => {
    const { container } = render(
      <MarkdownContent text={'Use `x`.\n\n```\nfirst\n```\n\n```bash\nsecond\n```'} />,
    );

    expect(screen.getAllByRole('button', { name: 'Copy' })).toHaveLength(2);
    const blocks = container.querySelectorAll('.code-block');
    expect(blocks).toHaveLength(2);
    for (const block of blocks) {
      expect(block.querySelector('button')).toHaveAttribute('type', 'button');
      expect(block.querySelector('pre')).toHaveAttribute('tabindex', '0');
    }
  });

  it('gives inline code no button', () => {
    render(<MarkdownContent text="Set `max_tokens` lower." />);

    expect(screen.queryByRole('button')).toBeNull();
  });

  it('copies exactly the code, without the final newline', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    stubClipboard({ writeText });
    render(<MarkdownContent text={`Run this:\n\n${FENCED}\n\nThen check the log.`} />);

    await clickCopy();

    expect(writeText).toHaveBeenCalledTimes(1);
    expect(writeText).toHaveBeenCalledWith(CODE);
  });

  it('removes only one trailing newline', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    stubClipboard({ writeText });
    // The block itself ends with an empty line.
    render(<MarkdownContent text={'```\nlast line\n\n```'} />);

    await clickCopy();

    expect(writeText).toHaveBeenCalledWith('last line\n');
  });

  it('says Copied politely, then Copy again after 2000 ms', async () => {
    stubClipboard({ writeText: vi.fn().mockResolvedValue(undefined) });
    render(<MarkdownContent text={FENCED} />);
    const button = screen.getByRole('button', { name: 'Copy' });

    await clickCopy();

    expect(button).toHaveAccessibleName('Copied');
    expect(screen.getByText('Copied')).toHaveAttribute('aria-live', 'polite');
    advance(1999);
    expect(button).toHaveAccessibleName('Copied');
    advance(1);
    expect(button).toHaveAccessibleName('Copy');
  });

  it.each([
    { when: 'the browser refuses', writeText: () => Promise.reject(new Error('denied')) },
    { when: 'there is no clipboard', writeText: undefined },
  ])('says Copy failed and keeps the code when $when', async ({ writeText }) => {
    stubClipboard(writeText && { writeText });
    const { container } = render(<MarkdownContent text={FENCED} />);

    await clickCopy();

    const button = screen.getByRole('button');
    expect(button).toHaveAccessibleName('Copy failed');
    expect(container.querySelector('pre code')?.textContent).toBe(`${CODE}\n`);
    advance(2000);
    expect(button).toHaveAccessibleName('Copy');
  });

  it('keeps saying Copied while more of the reply streams in after the block', async () => {
    stubClipboard({ writeText: vi.fn().mockResolvedValue(undefined) });
    const { rerender } = render(<MarkdownContent text={FENCED} />);
    await clickCopy();

    rerender(<MarkdownContent text={`${FENCED}\n\nThen run it again.`} />);

    expect(screen.getByText('Then run it again.')).toBeInTheDocument();
    expect(screen.getByRole('button')).toHaveAccessibleName('Copied');
  });
});

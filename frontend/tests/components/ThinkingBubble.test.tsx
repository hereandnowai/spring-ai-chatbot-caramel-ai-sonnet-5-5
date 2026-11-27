import { fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { ThinkingBubble } from '../../src/components/ThinkingBubble';

const toggle = () => screen.getByRole('button');

// Testing Library computes an empty accessible name for a `hidden` element, so a collapsed region
// cannot be queried by role and name together. Find it by role and check the label attribute.
const regions = () => {
  const found = screen.getAllByRole('region', { hidden: true });
  found.forEach((element) => expect(element).toHaveAttribute('aria-label', 'Thinking text'));
  return found;
};
const region = () => {
  const found = regions();
  expect(found).toHaveLength(1);
  return found[0]!;
};

/** What a screen reader is told and what is on screen must agree. */
function expectOpen(open: boolean) {
  expect(toggle()).toHaveAttribute('aria-expanded', String(open));
  if (open) {
    expect(screen.getByRole('region', { name: 'Thinking text' })).toBeVisible();
  } else {
    expect(region()).not.toBeVisible();
  }
}

describe('ThinkingBubble labels', () => {
  it('says it is thinking while the thinking streams', () => {
    render(<ThinkingBubble text="plan" status="streaming" startedAt={1_000} />);

    expect(toggle()).toHaveAccessibleName('Thinking...');
  });

  it.each([
    { ms: 0, label: 'Thought for 1 second' },
    { ms: 200, label: 'Thought for 1 second' },
    { ms: 1_000, label: 'Thought for 1 second' },
    { ms: 1_600, label: 'Thought for 2 seconds' },
    { ms: 12_400, label: 'Thought for 12 seconds' },
  ])('shows "$label" after $ms ms of thinking', ({ ms, label }) => {
    render(<ThinkingBubble text="plan" status="done" startedAt={5_000} endedAt={5_000 + ms} />);

    expect(toggle()).toHaveAccessibleName(label);
  });
});

describe('ThinkingBubble toggle', () => {
  it('is a real button that does not submit forms', () => {
    render(<ThinkingBubble text="plan" status="streaming" />);

    expect(toggle().tagName).toBe('BUTTON');
    expect(toggle()).toHaveAttribute('type', 'button');
  });

  it('opens and closes by pointer, Enter, and Space', async () => {
    const user = userEvent.setup();
    render(<ThinkingBubble text="plan" status="done" startedAt={0} endedAt={3_000} />);
    expectOpen(false);

    await user.click(toggle());
    expectOpen(true);
    await user.click(toggle());
    expectOpen(false);

    expect(toggle()).toHaveFocus();
    await user.keyboard('{Enter}');
    expectOpen(true);
    await user.keyboard('{Enter}');
    expectOpen(false);

    await user.keyboard(' ');
    expectOpen(true);
    await user.keyboard(' ');
    expectOpen(false);
  });

  it('points at its own region, with a different id for each bubble', () => {
    render(
      <>
        <ThinkingBubble text="first" status="streaming" />
        <ThinkingBubble text="second" status="done" startedAt={0} endedAt={1_000} />
      </>,
    );

    const ids = regions().map((r) => r.id);
    expect(ids).toHaveLength(2);
    const controlled = screen.getAllByRole('button').map((b) => b.getAttribute('aria-controls'));

    expect(ids[0]).not.toBe('');
    expect(ids[0]).not.toBe(ids[1]);
    expect(controlled).toEqual(ids);
  });

  it('keeps a quiet, focusable region in the page while collapsed', () => {
    render(<ThinkingBubble text="plan" status="done" startedAt={0} endedAt={1_000} />);

    expect(region()).toBeInTheDocument();
    expect(region()).toHaveAttribute('hidden');
    expect(region()).toHaveAttribute('aria-live', 'off');
    expect(region()).toHaveAttribute('tabindex', '0');
  });
});

describe('ThinkingBubble open state', () => {
  it('starts open while the thinking streams', () => {
    render(<ThinkingBubble text="plan" status="streaming" />);

    expectOpen(true);
  });

  it('starts closed when the answer had already started', () => {
    render(<ThinkingBubble text="late" status="done" startedAt={0} endedAt={0} />);

    expectOpen(false);
  });

  it('closes when the answer starts', () => {
    const { rerender } = render(<ThinkingBubble text="plan" status="streaming" startedAt={0} />);

    rerender(<ThinkingBubble text="plan" status="done" startedAt={0} endedAt={2_000} />);

    expectOpen(false);
  });

  it('stays closed when the user closed it and more thinking arrives', async () => {
    const { rerender } = render(<ThinkingBubble text="plan" status="streaming" />);
    await userEvent.click(toggle());

    rerender(<ThinkingBubble text="plan and more" status="streaming" />);

    expectOpen(false);
  });

  it('stays open when the user reopened it and late thinking arrives', async () => {
    const { rerender } = render(<ThinkingBubble text="plan" status="streaming" startedAt={0} />);
    rerender(<ThinkingBubble text="plan" status="done" startedAt={0} endedAt={2_000} />);
    await userEvent.click(toggle());

    rerender(<ThinkingBubble text="plan and more" status="done" startedAt={0} endedAt={2_000} />);

    expectOpen(true);
  });
});

describe('ThinkingBubble when the reply stops', () => {
  const stopped = <ThinkingBubble text="plan" status="stopped" startedAt={0} endedAt={2_000} />;
  const done = <ThinkingBubble text="plan" status="done" startedAt={0} endedAt={2_000} />;
  const streaming = <ThinkingBubble text="plan" status="streaming" startedAt={0} />;

  it('says it stopped', () => {
    render(stopped);

    expect(toggle()).toHaveAccessibleName('Stopped');
  });

  it('stays open if it was open while the thinking streamed', () => {
    const { rerender } = render(streaming);

    rerender(stopped);

    expect(toggle()).toHaveAccessibleName('Stopped');
    expectOpen(true);
  });

  it('stays closed if the user had closed it', async () => {
    const { rerender } = render(streaming);
    await userEvent.click(toggle());

    rerender(stopped);

    expect(toggle()).toHaveAccessibleName('Stopped');
    expectOpen(false);
  });

  it('stays closed when the answer had started before the failure', () => {
    const { rerender } = render(done);

    rerender(stopped);

    expect(toggle()).toHaveAccessibleName('Stopped');
    expectOpen(false);
  });

  it('stays open when the user had reopened it before the failure', async () => {
    const { rerender } = render(done);
    await userEvent.click(toggle());

    rerender(stopped);

    expect(toggle()).toHaveAccessibleName('Stopped');
    expectOpen(true);
  });

  it('can still be opened and closed, with its text kept', async () => {
    render(stopped);
    expectOpen(false);

    await userEvent.click(toggle());
    expectOpen(true);
    expect(region()).toHaveTextContent('plan');

    await userEvent.click(toggle());
    expectOpen(false);
    expect(region()).toHaveTextContent('plan');
  });
});

describe('ThinkingBubble scrolling', () => {
  /** jsdom has no layout, so give the region a 100px window onto 500px of text. */
  function fakeLayout(element: HTMLElement) {
    Object.defineProperty(element, 'scrollHeight', { value: 500, configurable: true });
    Object.defineProperty(element, 'clientHeight', { value: 100, configurable: true });
    Object.defineProperty(element, 'scrollTop', { value: 0, writable: true, configurable: true });
  }

  it('keeps the newest thinking in view unless the user has scrolled up', () => {
    const { rerender } = render(<ThinkingBubble text="a" status="streaming" />);
    const box = region();
    fakeLayout(box);

    rerender(<ThinkingBubble text="ab" status="streaming" />);
    expect(box.scrollTop).toBe(500);

    // The user scrolls up to read: new text must not pull them back down.
    box.scrollTop = 50;
    fireEvent.scroll(box);
    rerender(<ThinkingBubble text="abc" status="streaming" />);
    expect(box.scrollTop).toBe(50);

    // Back at the bottom (500 - 100): following resumes.
    box.scrollTop = 400;
    fireEvent.scroll(box);
    rerender(<ThinkingBubble text="abcd" status="streaming" />);
    expect(box.scrollTop).toBe(500);
  });
});

describe('ThinkingBubble text', () => {
  it('shows markup and Markdown literally', () => {
    const text = '<b>x</b> **y** [l](http://a)';
    const { container } = render(<ThinkingBubble text={text} status="streaming" />);

    expect(region().textContent).toBe(text);
    expect(container.querySelector('b, strong, a')).toBeNull();
  });
});

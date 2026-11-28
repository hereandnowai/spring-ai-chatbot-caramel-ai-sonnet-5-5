import { useAuth } from './auth/AuthProvider';
import { ChatWindow } from './components/ChatWindow';
import { SignUpForm } from './components/SignUpForm';

/** The chat for a signed-in user, and the account form for everyone else. */
export default function App() {
  const { user } = useAuth();
  // Keyed by user, so that one account never sees another's chat.
  return user ? <ChatWindow key={user.id} /> : <SignUpForm />;
}

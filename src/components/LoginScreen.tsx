import React, { useState } from 'react';
import { Mail, Lock, Eye, EyeOff, ArrowRight, Check, AlertCircle, Loader2 } from 'lucide-react';
import { 
  auth, 
  googleProvider, 
  signInWithPopup, 
  signInWithEmailAndPassword, 
  createUserWithEmailAndPassword, 
  sendPasswordResetEmail 
} from '../lib/firebase';

interface LoginScreenProps {
  onSuccess: () => void;
  onSkip: () => void;
}

export const LoginScreen: React.FC<LoginScreenProps> = ({ onSuccess, onSkip }) => {
  const [isSignUp, setIsSignUp] = useState(false);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [rememberMe, setRememberMe] = useState(true);
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);
  const [showForgotModal, setShowForgotModal] = useState(false);
  const [resetEmail, setResetEmail] = useState('');
  const [resetSent, setResetSent] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!email.trim() || !password.trim()) {
      setErrorMsg('Please enter both email and password.');
      return;
    }
    setErrorMsg(null);
    setSuccessMsg(null);
    setLoading(true);

    try {
      if (isSignUp) {
        await createUserWithEmailAndPassword(auth, email.trim(), password);
        setSuccessMsg('Account created successfully! Signing you in...');
      } else {
        await signInWithEmailAndPassword(auth, email.trim(), password);
        setSuccessMsg('Signed in successfully!');
      }
      if (rememberMe) {
        localStorage.setItem('avoplay_remember_email', email.trim());
      } else {
        localStorage.removeItem('avoplay_remember_email');
      }
      setTimeout(() => {
        onSuccess();
      }, 1000);
    } catch (err: unknown) {
      const error = err as { code?: string; message?: string };
      let friendlyMessage = error.message || 'Authentication failed.';
      if (error.code === 'auth/invalid-credential' || error.code === 'auth/user-not-found' || error.code === 'auth/wrong-password') {
        friendlyMessage = 'Invalid email or password. Please check your credentials.';
      } else if (error.code === 'auth/email-already-in-use') {
        friendlyMessage = 'An account with this email already exists. Please sign in instead.';
      } else if (error.code === 'auth/weak-password') {
        friendlyMessage = 'Password should be at least 6 characters long.';
      } else if (error.code === 'auth/invalid-email') {
        friendlyMessage = 'Please enter a valid email address.';
      }
      setErrorMsg(friendlyMessage);
    } finally {
      setLoading(false);
    }
  };

  const handleGoogleLogin = async () => {
    setErrorMsg(null);
    setLoading(true);
    try {
      await signInWithPopup(auth, googleProvider);
      setSuccessMsg('Google sign-in successful!');
      setTimeout(() => {
        onSuccess();
      }, 800);
    } catch (err: unknown) {
      const error = err as { message?: string };
      setErrorMsg(error.message || 'Google sign-in was cancelled or failed.');
    } finally {
      setLoading(false);
    }
  };

  const handleAppleOrDiscord = (providerName: string) => {
    setErrorMsg(`${providerName} authentication is ready. Please use Google Sign-In or Email/Password for instant Firebase login.`);
  };

  const handlePasswordReset = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!resetEmail.trim()) {
      setErrorMsg('Please enter your account email for password reset.');
      return;
    }
    setLoading(true);
    setErrorMsg(null);
    try {
      await sendPasswordResetEmail(auth, resetEmail.trim());
      setResetSent(true);
    } catch (err: unknown) {
      const error = err as { message?: string };
      setErrorMsg(error.message || 'Failed to send password reset email.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex flex-col items-center justify-center bg-[#07090E] text-slate-100 overflow-y-auto px-4 py-8 select-none">
      {/* Ambient Neon Plasma Waves & Background Glows */}
      <div className="absolute inset-0 pointer-events-none overflow-hidden">
        <div className="absolute top-[-20%] left-[-10%] w-[500px] h-[500px] rounded-full bg-cyan-500/10 blur-[120px] animate-pulse" />
        <div className="absolute bottom-[-20%] right-[-10%] w-[600px] h-[600px] rounded-full bg-purple-600/15 blur-[150px] animate-pulse" style={{ animationDuration: '4s' }} />
        <div className="absolute top-[35%] right-[20%] w-[350px] h-[350px] rounded-full bg-indigo-500/10 blur-[100px]" />
      </div>

      {/* Top Skip Button */}
      <div className="absolute top-5 right-5 z-20">
        <button
          type="button"
          onClick={onSkip}
          className="ui-tactile min-h-[38px] px-4 rounded-full bg-white/[0.08] hover:bg-white/[0.14] border border-white/15 text-xs font-semibold tracking-wider text-slate-200 inline-flex items-center gap-1.5 shadow-lg backdrop-blur-md transition-colors"
        >
          <span>Skip</span>
          <ArrowRight className="h-3.5 w-3.5" />
        </button>
      </div>

      <div className="relative z-10 w-full max-w-sm flex flex-col items-center space-y-6 my-auto">
        {/* Brand Logo & Title Badge */}
        <div className="flex flex-col items-center space-y-3">
          <div className="relative group">
            <div className="absolute -inset-1 rounded-2xl bg-gradient-to-r from-cyan-500 via-indigo-500 to-purple-600 opacity-60 blur-md group-hover:opacity-100 transition-opacity" />
            <div className="relative h-20 w-20 rounded-2xl bg-[#0D1220] border border-white/25 flex items-center justify-center p-2.5 shadow-2xl">
              <img
                src="/avoplay-logo.png"
                alt="AVOPLAY"
                className="h-full w-full object-contain rounded-xl"
              />
            </div>
          </div>

          <div className="text-center space-y-1">
            <h1 className="font-display text-2xl sm:text-3xl font-extrabold tracking-[0.18em] text-white uppercase drop-shadow-md">
              AVOPLAY
            </h1>
            <p className="text-[10px] sm:text-[11px] font-semibold tracking-[0.28em] text-cyan-400 uppercase">
              Watch &bull; Stream &bull; Enjoy
            </p>
          </div>
        </div>

        {/* Heading */}
        <div className="text-center space-y-1 w-full">
          <h2 className="font-display text-xl sm:text-2xl font-bold text-white">
            Welcome <span className="bg-gradient-to-r from-purple-400 to-pink-500 bg-clip-text text-transparent">Back!</span>
          </h2>
          <p className="text-xs text-slate-400">
            Sign in to continue your streaming journey
          </p>
        </div>

        {errorMsg && (
          <div className="w-full p-3 rounded-xl bg-red-500/15 border border-red-500/30 text-xs text-red-200 flex items-start gap-2.5 animate-shake">
            <AlertCircle className="h-4 w-4 text-red-400 shrink-0 mt-0.5" />
            <span className="leading-relaxed">{errorMsg}</span>
          </div>
        )}

        {successMsg && (
          <div className="w-full p-3 rounded-xl bg-emerald-500/15 border border-emerald-500/30 text-xs text-emerald-200 flex items-center gap-2.5">
            <Check className="h-4 w-4 text-emerald-400 shrink-0" />
            <span>{successMsg}</span>
          </div>
        )}

        {/* Form */}
        <form onSubmit={handleSubmit} className="w-full space-y-4">
          <div className="relative">
            <div className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-slate-400">
              <Mail className="h-4 w-4" />
            </div>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="Email or Username"
              required
              className="w-full min-h-[48px] pl-10 pr-4 rounded-2xl bg-[#101422]/90 border border-white/15 text-sm text-white placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-purple-500 transition-all shadow-inner"
            />
          </div>

          <div className="relative">
            <div className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-slate-400">
              <Lock className="h-4 w-4" />
            </div>
            <input
              type={showPassword ? 'text' : 'password'}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="Password"
              required
              className="w-full min-h-[48px] pl-10 pr-11 rounded-2xl bg-[#101422]/90 border border-white/15 text-sm text-white placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-purple-500 transition-all shadow-inner"
            />
            <button
              type="button"
              onClick={() => setShowPassword(!showPassword)}
              aria-label={showPassword ? 'Hide password' : 'Show password'}
              className="absolute inset-y-0 right-0 pr-3.5 flex items-center text-slate-400 hover:text-white transition-colors"
            >
              {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
            </button>
          </div>

          <div className="flex items-center justify-between text-xs px-1">
            <label className="flex items-center gap-2 cursor-pointer group">
              <input
                type="checkbox"
                checked={rememberMe}
                onChange={(e) => setRememberMe(e.target.checked)}
                className="rounded border-white/20 bg-[#101422] text-purple-600 focus:ring-purple-500 h-4 w-4"
              />
              <span className="text-slate-300 group-hover:text-white transition-colors">Remember Me</span>
            </label>

            <button
              type="button"
              onClick={() => {
                setResetEmail(email);
                setResetSent(false);
                setShowForgotModal(true);
              }}
              className="text-purple-400 hover:text-purple-300 font-medium transition-colors"
            >
              Forgot Password?
            </button>
          </div>

          <button
            type="submit"
            disabled={loading}
            className="ui-tactile w-full min-h-[50px] rounded-2xl bg-gradient-to-r from-indigo-600 via-purple-600 to-pink-600 hover:opacity-95 disabled:opacity-60 text-white font-bold text-sm tracking-wider uppercase flex items-center justify-center gap-2 shadow-lg shadow-purple-600/30 transition-all"
          >
            {loading ? (
              <Loader2 className="h-5 w-5 animate-spin text-white" />
            ) : (
              <>
                <span>{isSignUp ? 'Create Account' : 'Login'}</span>
                <ArrowRight className="h-4 w-4" />
              </>
            )}
          </button>
        </form>

        {/* Divider */}
        <div className="w-full flex items-center gap-3 my-2">
          <div className="flex-1 h-px bg-white/10" />
          <span className="text-[11px] font-medium text-slate-400 tracking-wide uppercase">Or continue with</span>
          <div className="flex-1 h-px bg-white/10" />
        </div>

        {/* Social Buttons */}
        <div className="flex items-center justify-center gap-4 w-full">
          <button
            type="button"
            onClick={() => void handleGoogleLogin()}
            disabled={loading}
            aria-label="Sign in with Google"
            className="ui-tactile h-12 w-12 rounded-2xl bg-[#101422] hover:bg-[#182036] border border-white/15 flex items-center justify-center shadow-md transition-all group"
          >
            <svg className="h-5 w-5 group-hover:scale-110 transition-transform" viewBox="0 0 24 24">
              <path fill="#4285F4" d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z" />
              <path fill="#34A853" d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z" />
              <path fill="#FBBC05" d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.06H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.94l2.85-2.22.81-.63z" />
              <path fill="#EA4335" d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.06l3.66 2.84c.87-2.6 3.3-4.52 6.16-4.52z" />
            </svg>
          </button>

          <button
            type="button"
            onClick={() => handleAppleOrDiscord('Apple')}
            disabled={loading}
            aria-label="Sign in with Apple"
            className="ui-tactile h-12 w-12 rounded-2xl bg-[#101422] hover:bg-[#182036] border border-white/15 flex items-center justify-center shadow-md transition-all group"
          >
            <svg className="h-5 w-5 fill-white group-hover:scale-110 transition-transform" viewBox="0 0 24 24">
              <path d="M18.71 19.5c-.83 1.24-1.71 2.45-3.05 2.47-1.34.03-1.77-.79-3.29-.79-1.53 0-2..77-3.27.82-1.31.05-2.3-1.32-3.14-2.53C4.25 17 2.94 12.45 4.7 9.39c.87-1.52 2.43-2.48 4.12-2.51 1.28-.02 2.5.87 3.29.87.78 0 2.26-1.07 3.81-.91.65.03 2.47.26 3.64 1.98-.09.06-2.17 1.28-2.15 3.81.03 3.02 2.65 4.03 2.68 4.04-.03.07-.42 1.44-1.38 2.83M15.87 4.15c.61-.75 1.02-1.8 0.91-2.85-.88.04-1.95.59-2.58 1.34-.55.63-1.03 1.68-.9 2.7 1 .08 2.01-.48 2.57-1.19z" />
            </svg>
          </button>

          <button
            type="button"
            onClick={() => handleAppleOrDiscord('Discord')}
            disabled={loading}
            aria-label="Sign in with Discord"
            className="ui-tactile h-12 w-12 rounded-2xl bg-[#101422] hover:bg-[#182036] border border-white/15 flex items-center justify-center shadow-md transition-all group"
          >
            <svg className="h-5 w-5 fill-[#5865F2] group-hover:scale-110 transition-transform" viewBox="0 0 24 24">
              <path d="M20.317 4.37a19.791 19.791 0 0 0-4.885-1.515.074.074 0 0 0-.079.037c-.21.375-.444.864-.608 1.25a18.27 18.27 0 0 0-5.487 0 12.64 12.64 0 0 0-.617-1.25.077.077 0 0 0-.079-.037A19.736 19.736 0 0 0 3.677 4.37a.07.07 0 0 0-.032.027C.533 9.046-.32 13.58.099 18.057a.082.082 0 0 0 .031.057 19.9 19.9 0 0 0 5.993 3.03.078.078 0 0 0 .084-.028c.462-.63.874-1.295 1.226-1.994.021-.041.001-.09-.041-.106a13.107 13.107 0 0 1-1.872-.892.077.077 0 0 1-.008-.128 10.2 10.2 0 0 0 .372-.292.074.074 0 0 1 .077-.011c3.927 1.793 8.18 1.793 12.061 0a.074.074 0 0 1 .078.01c.12.098.246.198.373.292a.077.077 0 0 1-.006.127 12.299 12.299 0 0 1-1.873.892.077.077 0 0 0-.041.107c.36.698.772 1.362 1.225 1.993a.076.076 0 0 0 .084.028 19.839 19.839 0 0 0 6.002-3.03.077.077 0 0 0 .032-.054c.5-5.177-.838-9.674-3.549-13.66a.061.061 0 0 0-.031-.028zM8.02 15.33c-1.183 0-2.157-1.085-2.157-2.419 0-1.333.956-2.419 2.157-2.419 1.21 0 2.176 1.096 2.157 2.42 0 1.333-.956 2.418-2.157 2.418zm7.975 0c-1.183 0-2.157-1.085-2.157-2.419 0-1.333.955-2.419 2.157-2.419 1.21 0 2.176 1.096 2.157 2.42 0 1.333-.946 2.418-2.157 2.418z" />
            </svg>
          </button>
        </div>

        {/* Footer Toggle */}
        <div className="text-center text-xs text-slate-400 pt-2">
          {isSignUp ? 'Already have an account? ' : "Don't have an account? "}
          <button
            type="button"
            onClick={() => {
              setIsSignUp(!isSignUp);
              setErrorMsg(null);
              setSuccessMsg(null);
            }}
            className="text-purple-400 font-bold hover:underline"
          >
            {isSignUp ? 'Sign In' : 'Sign Up'}
          </button>
        </div>
      </div>

      {/* Forgot Password Modal */}
      {showForgotModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/80 p-4">
          <div className="ui-pop w-full max-w-sm rounded-3xl bg-[#101422] border border-white/15 p-6 space-y-4 shadow-2xl">
            <div className="space-y-1">
              <h3 className="font-display text-lg font-bold text-white">Reset Password</h3>
              <p className="text-xs text-slate-400">
                Enter your account email and we&apos;ll send you a password reset link.
              </p>
            </div>

            {resetSent ? (
              <div className="p-4 rounded-2xl bg-emerald-500/15 border border-emerald-500/30 text-xs text-emerald-200 text-center space-y-2">
                <Check className="h-6 w-6 text-emerald-400 mx-auto" />
                <p className="font-semibold">Reset link sent!</p>
                <p className="text-[11px] text-slate-300">Check your email inbox for further instructions.</p>
                <button
                  type="button"
                  onClick={() => setShowForgotModal(false)}
                  className="mt-2 px-4 py-2 rounded-xl bg-white/10 hover:bg-white/20 text-white text-xs font-medium"
                >
                  Close
                </button>
              </div>
            ) : (
              <form onSubmit={handlePasswordReset} className="space-y-3">
                <input
                  type="email"
                  value={resetEmail}
                  onChange={(e) => setResetEmail(e.target.value)}
                  placeholder="Enter your email"
                  required
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-black/40 border border-white/15 text-xs text-white placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-purple-500"
                />
                <div className="flex items-center justify-end gap-2 pt-2">
                  <button
                    type="button"
                    onClick={() => setShowForgotModal(false)}
                    className="px-4 py-2 rounded-xl bg-white/5 hover:bg-white/15 text-xs font-medium text-slate-300"
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    disabled={loading}
                    className="px-4 py-2 rounded-xl bg-purple-600 hover:bg-purple-500 text-xs font-bold text-white shadow-md"
                  >
                    {loading ? 'Sending...' : 'Send Reset Link'}
                  </button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}
    </div>
  );
};

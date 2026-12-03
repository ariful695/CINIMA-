import { relations } from 'drizzle-orm';
import { integer, pgTable, serial, text, timestamp } from 'drizzle-orm/pg-core';

export const users = pgTable('users', {
  id: serial('id').primaryKey(),
  uid: text('uid').notNull().unique(),
  email: text('email').notNull(),
  createdAt: timestamp('created_at').defaultNow(),
});

export const musicPlaylistsTable = pgTable('music_playlists', {
  id: serial('id').primaryKey(),
  userId: integer('user_id').references(() => users.id).notNull(),
  title: text('title').notNull(),
  description: text('description'),
  coverUrl: text('cover_url'),
  createdAt: timestamp('created_at').defaultNow(),
});

export const usersRelations = relations(users, ({ many }) => ({
  playlists: many(musicPlaylistsTable),
}));

export const playlistsRelations = relations(musicPlaylistsTable, ({ one }) => ({
  user: one(users, {
    fields: [musicPlaylistsTable.userId],
    references: [users.id],
  }),
}));

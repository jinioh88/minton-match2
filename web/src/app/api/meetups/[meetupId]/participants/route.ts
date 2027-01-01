import { readOfMeetup } from "@/server/meetup-api";

export const GET = readOfMeetup("/participants", ["includeCanceled"]);

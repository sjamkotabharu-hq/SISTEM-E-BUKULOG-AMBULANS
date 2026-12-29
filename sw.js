
// ========================================
// SJAM - GOOGLE CHROME SERVICE WORKER V2
// ========================================

self.addEventListener('install',event=>{

  event.waitUntil(self.skipWaiting());

});


self.addEventListener('activate',event=>{

  event.waitUntil(self.clients.claim());

});


// ========================================
// APABILA NOTIFIKASI DITEKAN
// ========================================

self.addEventListener('notificationclick',event=>{

  event.notification.close();

  const data = event.notification.data || {};

  const target = new URL(
    './',
    self.registration.scope
  );

  const hasTrip = !!(data.tripId && data.rev);

  event.waitUntil((async()=>{

    const windows = await self.clients.matchAll({

      type:'window',

      includeUncontrolled:true

    });

    for(const client of windows){

      const url = new URL(client.url);

      if(
        url.origin !== target.origin ||
        (
          url.pathname !== target.pathname &&
          url.pathname !== target.pathname+'index.html'
        )
      )continue;

      try{

        const focused = await client.focus();

        if(hasTrip){

          (focused || client).postMessage({

            type:'SJAM_ARRIVAL',

            tripId:data.tripId,

            rev:data.rev

          });

        }

        return;

      }catch(error){

        console.warn(error);

      }

    }

    // Kekalkan maklumat perjalanan apabila
    // website perlu dibuka semula.

    if(hasTrip){

      target.hash = new URLSearchParams({

        sjamArrival:'1',

        tripId:data.tripId,

        rev:data.rev

      }).toString();

    }

    await self.clients.openWindow(target.href);

  })());

});
